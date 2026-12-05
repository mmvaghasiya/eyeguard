package com.eyeguard.app.data;

import java.util.ArrayList;
import java.util.List;

public final class Person {
    public String id;
    public String name = "";
    public Rules rules = new Rules();
    /** Personal calibration (feet x radians) for eye spacing, face width, eyes-to-mouth; 0 = use averages. */
    public float kEye, kFace, kMouth;
    public final List<float[]> faces = new ArrayList<>();

    public boolean calibrated() { return kEye > 0 && kFace > 0; }
}
