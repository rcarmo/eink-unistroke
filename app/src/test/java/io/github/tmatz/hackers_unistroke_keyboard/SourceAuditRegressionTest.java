package io.github.tmatz.hackers_unistroke_keyboard;
import android.app.Activity;
import android.os.Looper;
import android.os.SystemClock;
import android.view.*;
import android.view.inputmethod.BaseInputConnection;
import java.time.Duration;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=30)
@LooperMode(LooperMode.Mode.PAUSED)
public class SourceAuditRegressionTest {
  @Test public void imeThemeMustPreservePanelWindowSemantics() {
    ImeLifecycleTest.TestIme ime=Robolectric.buildService(ImeLifecycleTest.TestIme.class).create().get();
    android.util.TypedValue value=new android.util.TypedValue();
    assertTrue(ime.getTheme().resolveAttribute(android.R.attr.windowIsFloating,value,true));
    assertNotEquals("IME must retain panel-style floating window",0,value.data);
  }
  @Test public void delayedCursorMustNotRetainBorrowedMotionEvent() {
    Activity a=Robolectric.buildActivity(Activity.class).setup().get();
    MotionTrack track=new MotionTrack();
    MotionEvent event=MotionEvent.obtain(0,0,MotionEvent.ACTION_MOVE,25,30,0);
    track.set(new View(a),event);
    assertNotSame("retain a copy or coordinate snapshot, not framework-owned event",event,track.event());
    event.recycle();
    track.clear();
  }
  @Test public void shiftMustApplyToRecognizedText() {
    final String[] actual={null};
    IKeyboardService service=new IKeyboardService() {
      public void updateView() {} public boolean sendText(String s){actual[0]=s;return true;}
      public boolean sendKey(int a,int k,int m){return true;} public boolean sendKeyRepeat(int k,int m){return true;}
      public boolean isEditorActionRequested(){return false;} public boolean performEditorAction(){return true;}
    };
    KeyboardViewModel model=new KeyboardViewModel(service);
    model.setShiftOn(true); model.sendText("a");
    assertEquals("A",actual[0]);
  }
  private void dispatch(View v,long start,long time,int action,float x,float y) {
    MotionEvent e=MotionEvent.obtain(start,time,action,x,y,0);
    v.dispatchTouchEvent(e); e.recycle();
  }
  @Test public void actualOverlayLongPressThenReleaseMustNotCrash() {
    ImeLifecycleTest.TestIme ime=Robolectric.buildService(ImeLifecycleTest.TestIme.class).create().get();
    Activity a=Robolectric.buildActivity(Activity.class).setup().get();
    View root=ime.onCreateInputView(); a.setContentView(root);
    View overlay=root.findViewById(R.id.gestures_overlay);
    if (ime.connection == null) ime.connection = new BaseInputConnection(new View(a),false);
    ime.editor = new android.view.inputmethod.EditorInfo();
    ime.onStartInput(ime.editor, false);
    ime.onStartInputView(ime.editor, false);
    long t=SystemClock.uptimeMillis();
    dispatch(overlay,t,t,MotionEvent.ACTION_DOWN,40,40);
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350));
    dispatch(overlay,t,t+350,MotionEvent.ACTION_UP,40,40);
  }
  @Test public void oldStrokeMustNotCommitToNewEditorAfterFinish() {
    ImeLifecycleTest.TestIme ime=Robolectric.buildService(ImeLifecycleTest.TestIme.class).create().get();
    Activity a=Robolectric.buildActivity(Activity.class).setup().get();
    View root=ime.onCreateInputView(); a.setContentView(root);
    View overlay=root.findViewById(R.id.gestures_overlay);
    final int[] writes={0};
    ime.connection=new BaseInputConnection(new View(a),false) {
      @Override public boolean commitText(CharSequence s,int p){ writes[0]++;return true; }
      @Override public boolean sendKeyEvent(KeyEvent e){writes[0]++;return true;}
    };
    ime.editor = new android.view.inputmethod.EditorInfo();
    ime.onStartInput(ime.editor, false);
    ime.onStartInputView(ime.editor, false);
    long t=SystemClock.uptimeMillis();
    dispatch(overlay,t,t,MotionEvent.ACTION_DOWN,20,20);
    dispatch(overlay,t,t+30,MotionEvent.ACTION_MOVE,60,100);
    assertNotNull(((InkGestureView) overlay).getGesture());
    ime.onFinishInputView(false);
    ime.connection = new BaseInputConnection(new View(a),false) {
      @Override public boolean commitText(CharSequence s,int p){ writes[0]++;return true; }
      @Override public boolean sendKeyEvent(KeyEvent e){writes[0]++;return true;}
    };
    ime.onStartInput(ime.editor, false);
    ime.onStartInputView(ime.editor, false);
    dispatch(overlay,t,t+60,MotionEvent.ACTION_UP,100,20);
    assertEquals("old gesture must not commit after lifecycle cancellation",0,writes[0]);
  }
  @Test public void cancelledHeldKeyMustReleaseDownEvent() {
    Activity a=Robolectric.buildActivity(Activity.class).setup().get();
    View v=new View(a); a.setContentView(v);
    final int[] downs={0},ups={0};
    OnTouchKeyListener l=new OnTouchKeyListener(a,new ApplicationResources(a),KeyEvent.KEYCODE_DEL) {
      @Override protected void onKeyDown(int k){downs[0]++;}
      @Override protected void onKeyUp(int k){ups[0]++;}
    };
    v.setOnTouchListener(l);
    long t=SystemClock.uptimeMillis();dispatch(v,t,t,MotionEvent.ACTION_DOWN,10,10);
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600));
    assertEquals(1,downs[0]);l.cancel();
    assertEquals("each dispatched down needs a cancelled release",downs[0],ups[0]);
  }
}
