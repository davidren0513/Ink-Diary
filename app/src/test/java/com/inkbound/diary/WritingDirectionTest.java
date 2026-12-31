package com.inkbound.diary;

import org.junit.Test;
import static org.junit.Assert.*;

public class WritingDirectionTest {
    @Test public void postureUsesGravityNotTheShapeOfTheWord(){
        assertEquals(0,WritingDirection.fromGravity(0,9.8f,0,0));
        assertEquals(90,WritingDirection.fromGravity(9.8f,0,0,0));
        assertEquals(270,WritingDirection.fromGravity(-9.8f,0,0,0));
        assertEquals(180,WritingDirection.fromGravity(0,-9.8f,0,0));
        assertEquals(-1,WritingDirection.fromGravity(0,0,9.8f,0));
        assertEquals(-1,WritingDirection.fromGravity(6.9f,6.9f,0,0));
        assertEquals(-1,WritingDirection.fromGravity(30,0,0,0));
        assertEquals(-1,WritingDirection.fromGravity(Float.NaN,0,0,0));
    }
    @Test public void landscapeNativeDisplaysAreMappedToTheLockedPaper(){
        assertEquals(0,WritingDirection.fromGravity(9.8f,0,0,1));
        assertEquals(90,WritingDirection.fromGravity(0,-9.8f,0,1));
        assertEquals(270,WritingDirection.fromGravity(0,9.8f,0,1));
        assertEquals(0,WritingDirection.fromGravity(-9.8f,0,0,3));
    }
    @Test public void turningAfterPenUpDoesNotChangeThatTurn(){
        WritingDirection d=new WritingDirection();d.update(90,100);d.begin(110);d.end();d.update(0,200);
        assertEquals(90,d.result());d.clear();d.begin(210);assertEquals(0,d.result());
    }
    @Test public void turningDuringAStrokeOrBetweenStrokesFallsBackToPortrait(){
        WritingDirection d=new WritingDirection();d.update(270,100);d.begin(110);d.update(0,200);d.update(270,300);d.end();assertEquals(0,d.result());
        d.clear();d.update(90,400);d.begin(410);d.end();d.update(270,500);d.begin(510);d.end();assertEquals(0,d.result());
    }
    @Test public void UnknownOrStaleSampleDoesNotInheritPreviousLandscape(){
        WritingDirection d=new WritingDirection();d.begin(10);assertEquals(0,d.result());d.end();
        d.clear();d.update(90,100);d.begin(1701);assertEquals(0,d.result());d.end();
        d.clear();d.update(270,2000);d.begin(2001);d.update(-1,2100);d.update(270,2200);assertEquals(0,d.result());
    }
}
