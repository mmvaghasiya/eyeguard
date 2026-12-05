package com.eyeguard.app.data;

import java.util.ArrayList;
import java.util.List;

public final class Person {
    public String id;
    public String name = "";
    /** Minimum allowed distance, in feet. */
    public float limitFt = 1.5f;
    /** Personal calibration (feet x radians); 0 = not calibrated, use averages. */
    public float kEye, kFace;
    public final List<float[]> faces = new ArrayList<>();

    public boolean calibrated() { return kEye > 0 && kFace > 0; }
}
