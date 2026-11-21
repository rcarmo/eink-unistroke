package io.github.rcarmo.einkunistroke;

import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.os.IBinder;
import android.os.Parcel;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;

/**
 * Supernote (Nomad, Manta) firmware pen ink through the system "HandWrite" service.
 *
 * Written from the transaction contract documented by other Supernote projects
 * (inkread, KOReader's Supernote fork); no code was copied. The contract, as reported:
 * service "service_myservice" (older: "service.myservice"), interface token
 * "android.demo.IMyService"; every call writes the token, an app name, then ints:
 *   0 claim pen         0, 0
 *   1 disabled areas    count, then per rect: left, top, right|width, bottom|height, 0
 *                       (one rect 0,0,19999,19999 = disabled everywhere)
 *   2 pen               type, size, colour
 *   6 clear the overlay 255, 0
 * Rectangle fields 3–4 are reported both as width/height and as right/bottom, so the
 * keyboard only sends rects that are correct either way (see disabledAround).
 */
final class SupernoteFirmwareInk extends FirmwareInk {
    static final String[] SERVICES = {"service_myservice", "service.myservice"};
    static final String TOKEN = "android.demo.IMyService";
    static final String APP_NAME = "eink-unistroke";
    static final int TX_CLAIM = 0, TX_DISABLED_AREAS = 1, TX_PEN = 2, TX_CLEAR = 6;
    static final int DISABLE_EVERYWHERE = 19999;
    static final int PEN_FINELINER = 10, PEN_SIZE = 400, PEN_BLACK = 0;

    private final IBinder binder;
    private final Object eink;

    SupernoteFirmwareInk(IBinder binder, Object eink, Executor worker) {
        super(worker);
        this.binder = binder;
        this.eink = eink;
    }
    private SupernoteFirmwareInk(IBinder binder, Object eink) {
        super();
        this.binder = binder;
        this.eink = eink;
    }

    /**
     * The Nomad's service reports no interface name (device report, version 14), so a
     * missing name is accepted, as inkread does; the service itself checks the token we
     * send. A different, named interface is someone else's service and is refused.
     */
    static boolean acceptsDescriptor(String descriptor) {
        return descriptor == null || descriptor.isEmpty() || TOKEN.equals(descriptor);
    }

    static boolean isSupernote() {
        String id = (Build.MANUFACTURER + " " + Build.BRAND + " " + Build.MODEL).toLowerCase(Locale.ROOT);
        return id.contains("ratta") || id.contains("supernote");
    }

    /** Null unless this is a Supernote with the expected service and interface. */
    @android.annotation.SuppressLint("WrongConstant") // vendor "eink" service, not in the SDK
    static SupernoteFirmwareInk probe(Context context) throws Exception {
        if (!isSupernote()) return null;
        Method get = Class.forName("android.os.ServiceManager").getMethod("getService", String.class);
        for (String name : SERVICES) {
            IBinder binder = (IBinder) get.invoke(null, name);
            if (binder == null || !binder.isBinderAlive()) continue;
            String descriptor = binder.getInterfaceDescriptor();
            if (!acceptsDescriptor(descriptor)) {
                probeNote = "Supernote service " + name + " has unexpected interface \"" + descriptor + "\"";
                return null;
            }
            probeNote = "Supernote service " + name + (TOKEN.equals(descriptor)
                    ? " found" : " found (interface name not reported)");
            return new SupernoteFirmwareInk(binder, context.getSystemService("eink"));
        }
        probeNote = "Supernote pen service not found";
        return null;
    }

    /** Cleared at pen-up, as on Hanvon (requested after device testing, version 16). */
    @Override protected long clearHoldMs(long keyboardHoldMs) { return 0; }

    @Override String name() { return "Supernote firmware pen ink"; }

    /**
     * Version 18 stopped the keyboard redrawing during firmware strokes; on the Nomad the
     * ink trail stayed short and the result was reported worse. Draw the keyboard's own ink
     * as well, so each panel refresh shows the stroke so far and the firmware covers the nib.
     */
    @Override boolean keyboardAlsoDraws() { return true; }

    @Override protected void configure(Area area, boolean first) throws Exception {
        if (first) {
            send(TX_CLAIM, 0, 0);
            fullUiAuto(true);
            send(TX_PEN, PEN_FINELINER, PEN_SIZE, PEN_BLACK);
        }
        send(TX_DISABLED_AREAS, rects(disabledAround(area.rect, area.screenWidth, area.screenHeight)));
    }

    @Override protected void clearInk() throws Exception { send(TX_CLEAR, 255, 0); }

    /**
     * The firmware inks every pen movement outside the disabled areas, including a drag
     * that began in the app. While the pen is away from the writing area, disable
     * everywhere (as on release) but keep the pen; configure() re-enables the area.
     */
    @Override protected boolean canPause() { return true; }
    @Override protected void pauseInk() throws Exception {
        send(TX_DISABLED_AREAS, 1, 0, 0, DISABLE_EVERYWHERE, DISABLE_EVERYWHERE, 0);
    }

    @Override protected void releasePen() throws Exception {
        Exception first = null;
        try { send(TX_CLEAR, 255, 0); } catch (Exception e) { first = e; }
        try {
            send(TX_DISABLED_AREAS, 1, 0, 0, DISABLE_EVERYWHERE, DISABLE_EVERYWHERE, 0);
        } catch (Exception e) { if (first == null) first = e; }
        fullUiAuto(false);
        if (first != null) throw first;
    }

    /**
     * Up to four rectangles covering the screen outside the writing area, as
     * {left, top, right, bottom}. Each starts on the screen edge or keeps its right
     * and bottom past the writing area, so reading fields 3–4 as width/height only
     * makes a rect larger toward an already-disabled or off-screen region; it never
     * covers the writing area.
     */
    static List<int[]> disabledAround(Rect area, int width, int height) {
        List<int[]> out = new ArrayList<>();
        int l = clamp(area.left, width), t = clamp(area.top, height);
        int r = clamp(area.right, width), b = clamp(area.bottom, height);
        if (t > 0) out.add(new int[]{0, 0, width, t});
        if (b < height) out.add(new int[]{0, b, width, height});
        if (l > 0) out.add(new int[]{0, t, l, b});
        if (r < width) out.add(new int[]{r, t, width, b});
        return out;
    }
    private static int clamp(int v, int max) { return Math.max(0, Math.min(max, v)); }

    static int[] rects(List<int[]> rects) {
        int[] out = new int[1 + rects.size() * 5];
        out[0] = rects.size();
        int i = 1;
        for (int[] r : rects) {
            out[i++] = r[0]; out[i++] = r[1]; out[i++] = r[2]; out[i++] = r[3]; out[i++] = 0;
        }
        return out;
    }

    private void send(int code, int... values) throws Exception {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(TOKEN);
            data.writeString(APP_NAME);
            for (int v : values) data.writeInt(v);
            // false = the service did not recognise the call; a reply starting with an Android
            // exception code = it refused it (for example a wrong interface token). Either way
            // fall back to keyboard ink rather than leave the pen drawing nothing.
            if (!binder.transact(code, data, reply, 0)) {
                throw new IllegalStateException("Supernote service did not recognise call " + code);
            }
            if (reply.dataSize() >= 4) {
                int status = reply.readInt();
                if (status < 0 && status >= -12) {
                    reply.setDataPosition(0);
                    reply.readException();
                }
            }
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    /** Reported as display-only or ignored for sideloaded apps; harmless if absent. */
    private void fullUiAuto(boolean on) {
        if (eink == null) return;
        try {
            eink.getClass().getMethod("enableFullUiAuto", boolean.class).invoke(eink, on);
        } catch (Throwable ignored) { }
    }
}
