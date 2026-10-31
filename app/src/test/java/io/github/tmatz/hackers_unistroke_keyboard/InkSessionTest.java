package io.github.tmatz.hackers_unistroke_keyboard;

import android.app.Activity;
import android.gesture.GestureLibraries;
import android.gesture.GestureLibrary;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import java.time.Duration;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class) @Config(sdk=30) @LooperMode(LooperMode.Mode.PAUSED)
public class InkSessionTest {
    private final ImeLifecycleTest.TestIme ime=Robolectric.buildService(ImeLifecycleTest.TestIme.class).create().get();
    private final Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
    private final View root=ime.onCreateInputView();
    private int writes;
    private void start() {
        activity.setContentView(root);
        root.measure(View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(300,View.MeasureSpec.EXACTLY));
        root.layout(0,0,800,300);
        ime.connection=new BaseInputConnection(new View(activity),false) {
            @Override public boolean commitText(CharSequence s,int cursor){writes++;return true;}
            @Override public boolean sendKeyEvent(android.view.KeyEvent e){writes++;return true;}
        };
        ime.editor=new EditorInfo(); ime.onStartInput(ime.editor,false); ime.onStartInputView(ime.editor,false);
    }
    private void event(View view,int action,float x,float y) {
        long now=SystemClock.uptimeMillis(); MotionEvent e=MotionEvent.obtain(now,now,action,x,y,0);
        view.dispatchTouchEvent(e);e.recycle();
    }
    private void templateStroke(InkGestureView view) {
        GestureLibrary lib=GestureLibraries.fromRawResource(ime,R.raw.gestures_alphabet);assertTrue(lib.load());
        String label=lib.getGestureEntries().iterator().next();
        float[] points=lib.getGestures(label).get(0).getStrokes().get(0).points;
        event(view,MotionEvent.ACTION_DOWN,points[0],points[1]);
        for(int i=2;i<points.length;i+=2) event(view,MotionEvent.ACTION_MOVE,points[i],points[i+1]);
        event(view,MotionEvent.ACTION_UP,points[points.length-2],points[points.length-1]);
    }
    @Test public void freshRecognitionWorksAfterHideAndNewEditor() {
        start(); InkGestureView ink=root.findViewById(R.id.gestures_overlay);
        templateStroke(ink); assertTrue(writes>0); int before=writes;
        ime.onWindowHidden(); templateStroke(ink); assertEquals(before,writes);
        ime.onStartInput(ime.editor,false); ime.onStartInputView(ime.editor,false);
        templateStroke(ink); assertTrue(writes>before);
    }
    @Test public void changedConnectionWithoutLifecycleCannotReceiveOldStroke() {
        start(); InkGestureView ink=root.findViewById(R.id.gestures_overlay);
        event(ink,MotionEvent.ACTION_DOWN,20,20); event(ink,MotionEvent.ACTION_MOVE,80,100);
        ime.connection=new BaseInputConnection(new View(activity),false) {
            @Override public boolean commitText(CharSequence s,int cursor){writes++;return true;}
            @Override public boolean sendKeyEvent(android.view.KeyEvent e){writes++;return true;}
        };
        event(ink,MotionEvent.ACTION_UP,100,20);assertEquals(0,writes);
    }
    @Test public void secondPanelCancelsFirstAndPalmCancelsInk() {
        start(); InkGestureView left=root.findViewById(R.id.gestures_overlay), right=root.findViewById(R.id.gestures_overlay_num);
        event(left,MotionEvent.ACTION_DOWN,20,20);event(left,MotionEvent.ACTION_MOVE,80,90);
        event(right,MotionEvent.ACTION_DOWN,40,40);
        event(left,MotionEvent.ACTION_UP,100,20); assertEquals(0,writes);
        MotionEvent.PointerProperties pen=new MotionEvent.PointerProperties();pen.id=4;pen.toolType=MotionEvent.TOOL_TYPE_STYLUS;
        MotionEvent.PointerProperties palm=new MotionEvent.PointerProperties();palm.id=7;palm.toolType=MotionEvent.TOOL_TYPE_FINGER;
        MotionEvent.PointerCoords p=new MotionEvent.PointerCoords();p.x=50;p.y=50;p.pressure=1;
        long now=SystemClock.uptimeMillis();
        MotionEvent multi=MotionEvent.obtain(now,now,MotionEvent.ACTION_POINTER_DOWN|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),2,
            new MotionEvent.PointerProperties[]{pen,palm},new MotionEvent.PointerCoords[]{p,p},0,0,1,1,0,0,0,0);
        right.dispatchTouchEvent(multi);multi.recycle();
        event(right,MotionEvent.ACTION_UP,70,70);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));assertEquals(0,writes);
        templateStroke(left);assertTrue(writes>0);
    }
    @Test public void keyPickerLongPressCannotFireAfterWindowHide() {
        start(); View key=root.findViewById(R.id.button_key);
        event(key,MotionEvent.ACTION_DOWN,20,20);
        ime.onWindowHidden();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertTrue(ImeDiagnostics.recent(ime).contains("window hidden"));
        assertFalse(ImeDiagnostics.recent(ime).contains("picker requested"));
    }
    @Test public void detachedViewCannotSendKeysAfterRecreation() {
        start(); View oldEnter=root.findViewById(R.id.button_enter);
        View replacement=ime.onCreateInputView();activity.setContentView(replacement);
        ime.onStartInputView(ime.editor,false);
        event(oldEnter,MotionEvent.ACTION_DOWN,10,10);event(oldEnter,MotionEvent.ACTION_UP,10,10);
        assertEquals(0,writes);
        View enter=replacement.findViewById(R.id.button_enter);
        event(enter,MotionEvent.ACTION_DOWN,10,10);event(enter,MotionEvent.ACTION_UP,10,10);
        assertEquals(1,writes);
    }
    @Test public void keyPanelCanToggleTwiceAndStillAcceptFreshInk() {
        start();View key=root.findViewById(R.id.button_key),panel=root.findViewById(R.id.keyboard_area);
        event(key,MotionEvent.ACTION_DOWN,10,10);event(key,MotionEvent.ACTION_UP,10,10);
        assertEquals(View.VISIBLE,panel.getVisibility());
        event(key,MotionEvent.ACTION_DOWN,10,10);event(key,MotionEvent.ACTION_UP,10,10);
        assertEquals(View.INVISIBLE,panel.getVisibility());
        templateStroke(root.findViewById(R.id.gestures_overlay));assertTrue(writes>0);
    }
    @Test public void diagnosticsAreBoundedAndNeverContainEditorContents() {
        start();assertTrue(ime.sendText("PRIVATE-CAPTURE"));
        for(int i=0;i<40;i++) ImeDiagnostics.record(ime,"window hidden");
        String report=ImeDiagnostics.recent(ime);
        assertEquals(24,report.split("\n").length);assertFalse(report.contains("PRIVATE-CAPTURE"));
    }
}
