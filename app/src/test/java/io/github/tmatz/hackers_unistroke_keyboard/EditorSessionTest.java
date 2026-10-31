package io.github.tmatz.hackers_unistroke_keyboard;

import android.text.Editable;
import android.text.Selection;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=30)
public class EditorSessionTest {
    static class Connection extends BaseInputConnection {
        final Editable buffer = Editable.Factory.getInstance().newEditable("");
        final List<KeyEvent> events = new ArrayList<>();
        int action = -1;
        boolean reject;
        Connection() { super(new View(RuntimeEnvironment.getApplication()), true); Selection.setSelection(buffer, 0); }
        @Override public Editable getEditable() { return buffer; }
        @Override public boolean commitText(CharSequence text,int cursor) { return !reject && super.commitText(text,cursor); }
        @Override public boolean sendKeyEvent(KeyEvent e) { if (reject) return false; events.add(e); return true; }
        @Override public boolean performEditorAction(int id) { action=id; return !reject; }
        @Override public boolean deleteSurroundingTextInCodePoints(int before,int after) { return !reject && super.deleteSurroundingTextInCodePoints(before,after); }
        @Override public boolean deleteSurroundingText(int before,int after) { return !reject && super.deleteSurroundingText(before,after); }
    }
    private void key(EditorSession s,int code,int meta) {
        assertTrue(s.key(KeyEvent.ACTION_DOWN,code,meta,false));
        assertTrue(s.key(KeyEvent.ACTION_UP,code,meta,false));
    }
    @Test public void printableInputCommitsTextWithoutHardwareEvents() {
        EditorSession s=new EditorSession(); Connection c=new Connection(); s.start(c,new EditorInfo());
        key(s,KeyEvent.KEYCODE_A,KeyEvent.META_SHIFT_ON);
        key(s,KeyEvent.KEYCODE_1,0); key(s,KeyEvent.KEYCODE_SPACE,0); key(s,KeyEvent.KEYCODE_PERIOD,0);
        assertEquals("A1 .",c.buffer.toString()); assertTrue(c.events.isEmpty());
        assertTrue(s.text("界🚀"));
        key(s,KeyEvent.KEYCODE_DEL,0); assertEquals("A1 .界",c.buffer.toString());
        Selection.setSelection(c.buffer,0,2); key(s,KeyEvent.KEYCODE_DEL,0);
        assertEquals(" .界",c.buffer.toString());
        Selection.setSelection(c.buffer,0); key(s,KeyEvent.KEYCODE_FORWARD_DEL,0);
        assertEquals(".界",c.buffer.toString());
    }
    @Test public void utf16FallbackPreservesSurrogatePairsAndCapsKeysCommitText() {
        EditorSession s=new EditorSession(); Connection c=new Connection() {
            @Override public boolean deleteSurroundingTextInCodePoints(int before,int after){return false;}
        };
        s.start(c,new EditorInfo());assertTrue(s.text("a🚀b"));
        Selection.setSelection(c.buffer,3);key(s,KeyEvent.KEYCODE_DEL,0);assertEquals("ab",c.buffer.toString());
        c.buffer.clear();Selection.setSelection(c.buffer,0);assertTrue(s.text("🚀x"));
        Selection.setSelection(c.buffer,0);key(s,KeyEvent.KEYCODE_FORWARD_DEL,0);assertEquals("x",c.buffer.toString());
        Selection.setSelection(c.buffer,1);key(s,KeyEvent.KEYCODE_A,KeyEvent.META_CAPS_LOCK_ON);assertEquals("xA",c.buffer.toString());
    }
    @Test public void multilineAndCustomEditorActionsAreNotConfused() {
        EditorSession s=new EditorSession(); Connection c=new Connection(); EditorInfo info=new EditorInfo();
        info.imeOptions=EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_ENTER_ACTION;
        s.start(c,info); key(s,KeyEvent.KEYCODE_ENTER,0); assertEquals("\n",c.buffer.toString()); assertEquals(-1,c.action);
        info.imeOptions=EditorInfo.IME_ACTION_GO; info.actionLabel="Custom"; info.actionId=72;
        s.start(c,info); key(s,KeyEvent.KEYCODE_ENTER,0); assertEquals(72,c.action);
        info.actionLabel=null; info.actionId=99; s.start(c,info); key(s,KeyEvent.KEYCODE_ENTER,0); assertEquals(EditorInfo.IME_ACTION_GO,c.action);
        c.reject=true; assertFalse(s.enter()); assertEquals("\n",c.buffer.toString());
    }
    @Test public void rawKeysReleaseToOriginalOwnerInReverseOrderWithStableTimes() {
        EditorSession s=new EditorSession(); Connection old=new Connection(), next=new Connection();
        s.start(old,new EditorInfo()); long generation=s.generation();
        assertTrue(s.key(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_SHIFT_LEFT,0,false));
        assertTrue(s.key(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.META_SHIFT_ON,false));
        assertTrue(s.key(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.META_SHIFT_ON,true));
        assertEquals(1,old.events.get(2).getRepeatCount());
        long down=old.events.get(1).getDownTime();
        s.start(next,new EditorInfo());
        assertFalse(s.accepts(generation)); assertEquals(5,old.events.size());
        assertEquals(KeyEvent.KEYCODE_DPAD_RIGHT,old.events.get(3).getKeyCode());
        assertEquals(KeyEvent.ACTION_UP,old.events.get(3).getAction()); assertEquals(down,old.events.get(3).getDownTime());
        assertEquals(KeyEvent.KEYCODE_SHIFT_LEFT,old.events.get(4).getKeyCode());
        assertTrue(next.events.isEmpty()); assertFalse(s.key(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_RIGHT,0,false));
        assertFalse(s.key(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT,0,true));
    }
    @Test public void editorEndingSynchronouslyDuringDownStillGetsItsOwnRelease() {
        EditorSession s=new EditorSession();Connection next=new Connection();
        Connection old=new Connection() {
            @Override public boolean sendKeyEvent(KeyEvent event) {
                boolean accepted=super.sendKeyEvent(event);
                if(event.getAction()==KeyEvent.ACTION_DOWN)s.start(next,new EditorInfo());
                return accepted;
            }
        };
        s.start(old,new EditorInfo());
        assertFalse(s.key(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_LEFT,0,false));
        assertEquals(2,old.events.size());assertEquals(KeyEvent.ACTION_UP,old.events.get(1).getAction());
        assertTrue(next.events.isEmpty());assertTrue(s.owns(next));
    }
    @Test public void shortcutsStayRawAndFailedRepeatsDoNotLoseRelease() {
        EditorSession s=new EditorSession(); Connection c=new Connection(); s.start(c,new EditorInfo());
        assertTrue(s.key(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_A,KeyEvent.META_CTRL_ON,false));
        c.reject=true; assertFalse(s.key(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_A,KeyEvent.META_CTRL_ON,true));
        c.reject=false; s.cancelInteraction(); assertEquals(2,c.events.size());
        assertEquals(KeyEvent.ACTION_UP,c.events.get(1).getAction()); assertEquals("",c.buffer.toString());
    }
    @Test public void failedTextPreservesPendingShiftAndCapsApplyToUnicode() {
        final Connection c=new Connection(); final EditorSession s=new EditorSession();s.start(c,new EditorInfo());
        KeyboardViewModel model=new KeyboardViewModel(new IKeyboardService() {
            public void updateView(){} public boolean sendText(String value){return s.text(value);}
            public boolean sendKey(int a,int k,int m){return s.key(a,k,m,false);}
            public boolean sendKeyRepeat(int k,int m){return s.key(KeyEvent.ACTION_DOWN,k,m,true);}
            public boolean isEditorActionRequested(){return s.requestsAction();} public boolean performEditorAction(){return s.enter();}
        });
        model.setShiftOn(true); c.reject=true; model.sendText("é"); assertTrue(model.isShiftOn());
        model.key(KeyEvent.KEYCODE_DEL); assertTrue(model.isShiftOn());
        c.reject=false; model.sendText("é"); assertEquals("É",c.buffer.toString()); assertFalse(model.isShiftOn());
        model.key(KeyEvent.KEYCODE_SHIFT_LEFT);model.key(KeyEvent.KEYCODE_SHIFT_LEFT);assertTrue(model.isCapsLockOn());
        model.sendText("ß"); assertEquals("ÉSS",c.buffer.toString()); assertTrue(model.isCapsLockOn());
    }
}
