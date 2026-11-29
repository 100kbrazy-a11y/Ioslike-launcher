package com.ioslike.launcher;

/** A home-screen element that can enter "jiggle" edit mode and be dragged/removed. */
interface Editable {
    void setEditing(boolean editing);

    /** Hit test in the view's own coordinates: is this touch on the element (not the empty gap around it)? */
    boolean hitBody(float x, float y);

    /** Is this touch on the "-" remove badge? */
    boolean hitDelete(float x, float y);

    Item item();
}
