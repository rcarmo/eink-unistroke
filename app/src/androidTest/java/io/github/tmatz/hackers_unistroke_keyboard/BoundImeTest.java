package io.github.tmatz.hackers_unistroke_keyboard;

import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.gesture.Gesture;
import android.gesture.GestureLibraries;
import android.gesture.GestureLibrary;
import android.graphics.Rect;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

/** Opt-in test: binds the actual IME through Android and restores previous settings. */
@RunWith(AndroidJUnit4.class) @SdkSuppress(minSdkVersion=30)
public class BoundImeTest {
    private final Instrumentation instrumentation=InstrumentationRegistry.getInstrumentation();
    private final Context context=instrumentation.getTargetContext();
    private final String component=new ComponentName(context,GestureInputMethod.class).flattenToString();
    private String shell(String command) throws Exception {
        try (ParcelFileDescriptor fd=instrumentation.getUiAutomation().executeShellCommand(command);
             FileInputStream input=new FileInputStream(fd.getFileDescriptor());
             ByteArrayOutputStream output=new ByteArrayOutputStream()) {
            byte[] buffer=new byte[4096];int count;
            while((count=input.read(buffer))!=-1)output.write(buffer,0,count);
            return new String(output.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    private void awaitVisible(ActivityScenario<ImeTestActivity> scenario,boolean wanted) {
        long deadline=SystemClock.uptimeMillis()+12000;final boolean[] shown={false};
        do {
            scenario.onActivity(a->{WindowInsets insets=a.first.getRootWindowInsets();shown[0]=insets!=null&&insets.isVisible(WindowInsets.Type.ime());});
            if(shown[0]==wanted)return;
            SystemClock.sleep(100);
        } while(SystemClock.uptimeMillis()<deadline);
        fail("IME visibility did not become "+wanted);
    }
    private String js(ActivityScenario<ImeTestActivity> scenario,String expression) {
        AtomicReference<String> result=new AtomicReference<>();
        scenario.onActivity(a->a.web.evaluateJavascript(expression,result::set));
        long deadline=SystemClock.uptimeMillis()+5000;
        while(result.get()==null&&SystemClock.uptimeMillis()<deadline)SystemClock.sleep(50);
        assertNotNull("WebView script response timed out",result.get());return result.get();
    }
    private void inject(int action,float x,float y,long downTime) {
        MotionEvent.PointerProperties pen=new MotionEvent.PointerProperties();pen.id=0;pen.toolType=MotionEvent.TOOL_TYPE_STYLUS;
        MotionEvent.PointerCoords coords=new MotionEvent.PointerCoords();coords.x=x;coords.y=y;coords.pressure=action==MotionEvent.ACTION_UP?0:1;
        MotionEvent event=MotionEvent.obtain(downTime,SystemClock.uptimeMillis(),action,1,
                new MotionEvent.PointerProperties[]{pen},new MotionEvent.PointerCoords[]{coords},0,0,1,1,0,0,InputDevice.SOURCE_STYLUS,0);
        try {assertTrue("pen injection rejected",instrumentation.getUiAutomation().injectInputEvent(event,true));}
        finally {event.recycle();}
    }
    private void writeTemplate() {
        UiObject2 panel=UiDevice.getInstance(instrumentation).wait(Until.findObject(By.res(context.getPackageName(),"gestures_overlay")),5000);
        assertNotNull("alphabet panel absent from actual IME window",panel);
        Rect area=panel.getVisibleBounds();assertTrue(area.width()>20&&area.height()>20);
        GestureLibrary lib=GestureLibraries.fromRawResource(context,R.raw.gestures_alphabet);assertTrue(lib.load());
        String label=lib.getGestureEntries().stream().filter(s->s.matches("[a-zA-Z]")).findFirst().orElseThrow(()->new AssertionError("no alphabet template"));
        Gesture gesture=lib.getGestures(label).get(0);float[] points=gesture.getStrokes().get(0).points;
        android.graphics.RectF source=gesture.getBoundingBox();
        float scale=Math.min((area.width()-16)/Math.max(1f,source.width()),(area.height()-16)/Math.max(1f,source.height()));
        long start=SystemClock.uptimeMillis();
        for(int i=0;i<points.length;i+=2) {
            float x=area.left+8+(points[i]-source.left)*scale,y=area.top+8+(points[i+1]-source.top)*scale;
            inject(i==0?MotionEvent.ACTION_DOWN:MotionEvent.ACTION_MOVE,x,y,start);
        }
        inject(MotionEvent.ACTION_UP,area.left+8+(points[points.length-2]-source.left)*scale,
                area.top+8+(points[points.length-1]-source.top)*scale,start);
    }
    @Test public void bindShowHideSwitchNativeAndWebEditorsAndWrite() throws Exception {
        Assume.assumeTrue("explicit allowImeChange argument required",
                "true".equals(InstrumentationRegistry.getArguments().getString("allowImeChange")));
        String original=Settings.Secure.getString(context.getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);
        Assume.assumeTrue("keep an existing fallback keyboard",original!=null&&!original.isEmpty());
        InputMethodManager manager=(InputMethodManager)context.getSystemService(Context.INPUT_METHOD_SERVICE);
        boolean wasEnabled=false;
        for(InputMethodInfo info:manager.getEnabledInputMethodList())if(component.equals(info.getComponent().flattenToString()))wasEnabled=true;
        try {
            shell("ime enable "+component);shell("ime set "+component);
            assertEquals(ComponentName.unflattenFromString(component),ComponentName.unflattenFromString(Settings.Secure.getString(context.getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD)));
            try(ActivityScenario<ImeTestActivity> scenario=ActivityScenario.launch(ImeTestActivity.class)) {
                for(int i=0;i<3;i++) {
                    final boolean first=(i%2)==0;
                    scenario.onActivity(a->{android.widget.EditText field=first?a.first:a.second;field.setText("");field.requestFocus();manager.showSoftInput(field,InputMethodManager.SHOW_IMPLICIT);});
                    awaitVisible(scenario,true);
                    writeTemplate();
                    final boolean[] received={false};
                    long delivered=SystemClock.uptimeMillis()+5000;
                    do {
                        scenario.onActivity(a->received[0]=(first?a.first:a.second).length()>0);
                        if(!received[0])SystemClock.sleep(50);
                    } while(!received[0]&&SystemClock.uptimeMillis()<delivered);
                    assertTrue("native field did not receive handwriting",received[0]);
                    scenario.onActivity(a->manager.hideSoftInputFromWindow(a.first.getWindowToken(),0));
                    awaitVisible(scenario,false);
                }
                long ready=SystemClock.uptimeMillis()+10000;
                while(!"true".equals(js(scenario,"!!document.getElementById('editor')"))&&SystemClock.uptimeMillis()<ready)SystemClock.sleep(100);
                final int[] webPosition=new int[2];
                scenario.onActivity(a->{a.web.requestFocus();a.web.getLocationOnScreen(webPosition);});
                assertTrue(UiDevice.getInstance(instrumentation).click(webPosition[0]+30,webPosition[1]+30));
                assertEquals("\"editor\"",js(scenario,"document.activeElement.id"));
                scenario.onActivity(a->manager.showSoftInput(a.web,InputMethodManager.SHOW_IMPLICIT));
                awaitVisible(scenario,true);writeTemplate();
                long delivered=SystemClock.uptimeMillis()+5000;
                String length;
                do {
                    length=js(scenario,"document.getElementById('editor').textContent.trim().length");
                    if("0".equals(length))SystemClock.sleep(50);
                } while("0".equals(length)&&SystemClock.uptimeMillis()<delivered);
                assertTrue("contenteditable did not receive handwriting",length.matches("[1-9][0-9]*"));
                assertEquals(ComponentName.unflattenFromString(component),ComponentName.unflattenFromString(Settings.Secure.getString(context.getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD)));
            }
        } finally {
            shell("ime set "+original);
            if(!wasEnabled)shell("ime disable "+component);
            assertEquals("previous keyboard must be restored",ComponentName.unflattenFromString(original),ComponentName.unflattenFromString(Settings.Secure.getString(context.getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD)));
        }
    }
}
