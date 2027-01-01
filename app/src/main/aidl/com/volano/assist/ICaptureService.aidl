package com.volano.assist;

import com.volano.assist.ITouchListener;

interface ICaptureService {
    void destroy();
    boolean isReady();
    byte[] captureScreenJpeg(int quality, int maxWidth);
    String getForegroundPackage();
    boolean isInputAvailable();
    boolean isTouchInScreenRect(int left, int top, int right, int bottom);
    void setFireZone(int left, int top, int right, int bottom);
    void setTouchListener(ITouchListener l);
    boolean hasRecentTouchInFireZone(long withinMs);
}
