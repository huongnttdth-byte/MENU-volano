package com.volano.assist;

oneway interface ITouchListener {
    void onFireDown();
    void onFireUp();
    void onFireTick();
    void onForegroundChanged(String pkg);
}
