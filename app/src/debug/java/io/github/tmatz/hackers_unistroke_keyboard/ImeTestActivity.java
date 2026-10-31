package io.github.tmatz.hackers_unistroke_keyboard;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.LinearLayout;

/** Non-exported, debug-only offline native/WebView editor for IME instrumentation. */
public class ImeTestActivity extends Activity {
    public EditText first, second;
    public WebView web;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        first=field(root,InputType.TYPE_CLASS_TEXT);
        second=field(root,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        web=new WebView(this);
        // Static local test document only. No network permission is declared.
        web.getSettings().setJavaScriptEnabled(true);
        root.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
        web.loadDataWithBaseURL("https://ime-test.invalid/","<html><meta name='viewport' content='width=device-width,initial-scale=1'><body><div id='editor' contenteditable='true' style='min-height:120px;border:1px solid black'> </div></body></html>","text/html","UTF-8",null);
    }
    private EditText field(LinearLayout root,int type) {
        EditText field=new EditText(this);field.setInputType(type);
        root.addView(field,new LinearLayout.LayoutParams(-1,Math.round(64*getResources().getDisplayMetrics().density)));
        return field;
    }
    @Override public void onDestroy() { web.destroy();super.onDestroy(); }
}
