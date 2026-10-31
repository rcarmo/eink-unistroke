package io.github.tmatz.hackers_unistroke_keyboard;

import android.util.TypedValue;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="night")
public class ImeWindowTest {
    @Test public void softInputWindowKeepsPanelSizeAndNonFocusableFlags() {
        GestureInputMethod ime=Robolectric.buildService(GestureInputMethod.class).create().get();
        Window window=ime.getWindow().getWindow();assertNotNull(window);
        WindowManager.LayoutParams attrs=window.getAttributes();
        assertEquals(WindowManager.LayoutParams.TYPE_INPUT_METHOD,attrs.type);
        assertEquals(WindowManager.LayoutParams.MATCH_PARENT,attrs.width);
        assertEquals(WindowManager.LayoutParams.WRAP_CONTENT,attrs.height);
        assertEquals(Gravity.BOTTOM,attrs.gravity);
        assertTrue((attrs.flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)!=0);
        assertEquals(0,attrs.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        assertFalse(window.getDecorView().isForceDarkAllowed());
        TypedValue panel=new TypedValue();assertTrue(ime.getTheme().resolveAttribute(android.R.attr.windowIsTranslucent,panel,true));
        assertNotEquals(0,panel.data);
        ime.onDestroy();
    }
    @Test public void implicitTextShowIsNotRejectedByHardwareKeyboardConfiguration() {
        ImeLifecycleTest.TestIme ime=Robolectric.buildService(ImeLifecycleTest.TestIme.class).create().get();
        ime.editor=new android.view.inputmethod.EditorInfo();ime.editor.inputType=android.text.InputType.TYPE_CLASS_TEXT;
        ime.getResources().getConfiguration().keyboard=android.content.res.Configuration.KEYBOARD_QWERTY;
        ime.getResources().getConfiguration().hardKeyboardHidden=android.content.res.Configuration.HARDKEYBOARDHIDDEN_NO;
        assertTrue(ime.onShowInputRequested(0,false));
        ime.editor.inputType=android.text.InputType.TYPE_NULL;
        assertFalse(ime.onShowInputRequested(0,false));
        ime.onDestroy();
    }
    @Test public void setupKeepsActivityWindowRatherThanPanelTheme() {
        SetupActivity activity=Robolectric.buildActivity(SetupActivity.class).setup().get();
        TypedValue floating=new TypedValue();assertTrue(activity.getTheme().resolveAttribute(android.R.attr.windowIsFloating,floating,true));
        assertEquals(0,floating.data);
    }
}
