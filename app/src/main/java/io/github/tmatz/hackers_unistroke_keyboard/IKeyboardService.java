package io.github.tmatz.hackers_unistroke_keyboard;

interface IKeyboardService
{
    void updateView();

    boolean sendText(String text);

    boolean sendKey(int action, int keyCode, int metaState);

    boolean sendKeyRepeat(int keyCode, int metaState);

    boolean isEditorActionRequested();

    boolean performEditorAction();
}

