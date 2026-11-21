/*
 * Portions adapted from Hanvon Ink SDK 0.2.1 (https://github.com/jdkruzr/hanvon-ink-sdk):
 * the vendor method signatures, session order (open, configure, activate, suspend,
 * close) and the screen-to-digitizer coordinate mapping.
 * Copyright 2026 Hanvon Ink SDK contributors. Licensed under the Apache License,
 * Version 2.0; see third_party/hanvon-ink-sdk/LICENSE and NOTICE.
 * Modifications for an input-method window: Java port, no window-focus gate,
 * no retained-frame handoff, fixed black pen. Not affiliated with Hanvon or Penstar.
 */
package io.github.tmatz.hackers_unistroke_keyboard;

import android.content.Context;
import android.graphics.Rect;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * Hanvon (and Penstar, a rebadged Hanvon M10) native pen ink through the vendor
 * "hvpen" framework service. The firmware draws while the pen is inside the area
 * set with setDrawArea; resetData() wipes it.
 *
 * Differences from the SDK, because the keyboard is an input-method window:
 * the SDK only draws while its view has window focus, which a keyboard never has;
 * here the keyboard's own show/hide lifecycle decides. resetData() is global in this
 * firmware, so it only runs while the keyboard owns the area.
 */
final class HanvonFirmwareInk extends FirmwareInk {
    static final int DRAW_MODE_CONTINUOUS = 0, PEN_PENCIL = 15, COLOR_BLACK = 1, WIDTH_PX = 4;

    interface Vendor {
        Object call(String name, Object... args) throws Exception;
        Object newListener();
    }

    private final Vendor vendor;
    private final int origin;
    private long handle;
    private Object listener;

    HanvonFirmwareInk(Vendor vendor, int origin, Executor worker) {
        super(worker);
        this.vendor = vendor;
        this.origin = origin;
    }
    private HanvonFirmwareInk(Vendor vendor, int origin) {
        super();
        this.vendor = vendor;
        this.origin = origin;
    }

    /** Null unless every required vendor method exists and the coordinate origin is known. */
    @android.annotation.SuppressLint("WrongConstant") // vendor service, not in the SDK
    static HanvonFirmwareInk probe(Context context) throws Exception {
        Object manager = context.getSystemService("hvpen");
        if (manager == null) return null;
        Class<?> listenerType = Class.forName("android.os.HvPenDrawListener");
        Class<?> i = int.class, l = long.class, b = boolean.class;
        Map<String, Class<?>[]> signatures = new HashMap<>();
        signatures.put("initService", new Class<?>[]{i, i, i, i, listenerType});
        signatures.put("endService", new Class<?>[]{l, listenerType});
        signatures.put("setDrawArea", new Class<?>[]{l, i, i, i, i});
        signatures.put("setExceptionArea", new Class<?>[]{l, i, i, i, i});
        signatures.put("setDrawStatus", new Class<?>[]{l, i});
        signatures.put("setPen", new Class<?>[]{l, i});
        signatures.put("setPenWidth", new Class<?>[]{l, i});
        signatures.put("setPenColor", new Class<?>[]{l, i});
        signatures.put("enablePen", new Class<?>[]{l, b});
        signatures.put("setAreaActive", new Class<?>[]{l, b});
        signatures.put("setOrientation", new Class<?>[]{i});
        signatures.put("resetData", new Class<?>[]{});
        signatures.put("getScreenOrgPos", new Class<?>[]{});
        Map<String, Method> methods = new HashMap<>();
        for (Map.Entry<String, Class<?>[]> entry : signatures.entrySet()) {
            try {
                methods.put(entry.getKey(), manager.getClass().getMethod(entry.getKey(), entry.getValue()));
            } catch (NoSuchMethodException missing) {
                probeNote = "Hanvon pen service lacks " + entry.getKey();
                return null;
            }
        }
        int origin = ((Number) methods.get("getScreenOrgPos").invoke(manager)).intValue();
        if (origin < 0 || origin > 2) {
            probeNote = "Hanvon pen service has unknown coordinate origin " + origin;
            return null;
        }
        Vendor vendor = new Vendor() {
            @Override public Object call(String name, Object... args) throws Exception {
                try {
                    return methods.get(name).invoke(manager, args);
                } catch (InvocationTargetException e) {
                    Throwable cause = e.getTargetException();
                    throw cause instanceof Exception ? (Exception) cause : new RuntimeException(cause);
                }
            }
            @Override public Object newListener() {
                // Pen packets are not needed: the keyboard recognises Android touch events.
                return Proxy.newProxyInstance(listenerType.getClassLoader(), new Class<?>[]{listenerType},
                        (proxy, method, args) -> {
                            switch (method.getName()) {
                                case "hashCode": return System.identityHashCode(proxy);
                                case "equals": return args != null && proxy == args[0];
                                case "toString": return "NomadUnistrokeInkListener";
                                default: return null;
                            }
                        });
            }
        };
        return new HanvonFirmwareInk(vendor, origin);
    }

    /** Hanvon's ink is shown as it is drawn (device report, version 15), so it is cleared at pen-up. */
    @Override protected long clearHoldMs(long keyboardHoldMs) { return 0; }

    @Override String name() { return "Hanvon native pen ink"; }

    @Override protected void configure(Area area, boolean first) throws Exception {
        if (handle == 0) {
            listener = vendor.newListener();
            long created = ((Number) vendor.call("initService", 0, 0, 0, 0, listener)).longValue();
            if (created == 0) { listener = null; throw new IllegalStateException("initService returned no area"); }
            handle = created;
            vendor.call("setAreaActive", handle, false);
            vendor.call("enablePen", handle, false);
            vendor.call("setPen", handle, PEN_PENCIL);
            vendor.call("setPenColor", handle, COLOR_BLACK);
            vendor.call("setPenWidth", handle, WIDTH_PX);
            vendor.call("setDrawStatus", handle, DRAW_MODE_CONTINUOUS);
        }
        Coordinates map = new Coordinates(origin, area.rotation, area.screenWidth, area.screenHeight);
        int[] r = map.toNative(area.rect);
        vendor.call("enablePen", handle, false);
        vendor.call("setAreaActive", handle, false);
        vendor.call("setOrientation", map.orientation());
        vendor.call("setDrawArea", handle, r[0], r[1], r[2], r[3]);
        vendor.call("setExceptionArea", handle, 0, 0, 0, 0);
        vendor.call("setAreaActive", handle, true);
        vendor.call("enablePen", handle, true);
    }

    @Override protected void clearInk() throws Exception { vendor.call("resetData"); }

    @Override protected void releasePen() throws Exception {
        long owned = handle;
        Object callback = listener;
        handle = 0;
        listener = null;
        if (owned == 0) return;
        Exception first = null;
        try { vendor.call("enablePen", owned, false); } catch (Exception e) { first = e; }
        try { vendor.call("setAreaActive", owned, false); } catch (Exception e) { if (first == null) first = e; }
        try { vendor.call("endService", owned, callback); } catch (Exception e) { if (first == null) first = e; }
        if (first != null) throw first;
    }

    /** Screen pixels to digitizer coordinates for origin 0–2 and display rotation 0–3. */
    static final class Coordinates {
        final int origin, rotation;
        final float width, height;
        private final int turn;
        Coordinates(int origin, int rotation, float width, float height) {
            if (origin < 0 || origin > 2 || rotation < 0 || rotation > 3 || width <= 0 || height <= 0)
                throw new IllegalArgumentException("unsupported geometry");
            this.origin = origin;
            this.rotation = rotation;
            this.width = width;
            this.height = height;
            turn = (rotation + (origin == 0 ? 3 : origin == 1 ? 1 : 0)) % 4;
        }
        int orientation() { return (origin == 0 ? 11 : origin == 1 ? 7 : 3) + rotation; }
        float[] toNative(float x, float y) {
            switch (turn) {
                case 0: return new float[]{x, y};
                case 1: return new float[]{height - y, x};
                case 2: return new float[]{width - x, height - y};
                default: return new float[]{y, width - x};
            }
        }
        /** {left, top, right, bottom}, rounded outward. */
        int[] toNative(Rect r) {
            float[][] corners = {toNative(r.left, r.top), toNative(r.right, r.top),
                    toNative(r.left, r.bottom), toNative(r.right, r.bottom)};
            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            for (float[] p : corners) {
                minX = Math.min(minX, p[0]); minY = Math.min(minY, p[1]);
                maxX = Math.max(maxX, p[0]); maxY = Math.max(maxY, p[1]);
            }
            return new int[]{(int) Math.floor(minX), (int) Math.floor(minY),
                    (int) Math.ceil(maxX), (int) Math.ceil(maxY)};
        }
    }
}
