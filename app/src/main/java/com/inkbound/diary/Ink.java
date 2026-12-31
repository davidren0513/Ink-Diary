package com.inkbound.diary;

import java.util.ArrayList;
import java.util.List;

/** Coordinates are fractions of the paper size, independent of rotation and density. */
public final class Ink {
    public static final class Point {
        public final float x, y, pressure;
        public final long time;
        public Point(float x, float y, float pressure, long time) {
            this.x=x; this.y=y; this.pressure=pressure; this.time=time;
        }
    }
    public static final class Stroke {
        public final List<Point> points = new ArrayList<>();
        public void add(float x, float y, float pressure, long time) { points.add(new Point(x,y,pressure,time)); }
    }
    public static List<Stroke> copy(List<Stroke> strokes) {
        List<Stroke> result=new ArrayList<>();
        for (Stroke s:strokes) { Stroke c=new Stroke(); c.points.addAll(s.points); result.add(c); }
        return result;
    }
    private Ink() {}
}
