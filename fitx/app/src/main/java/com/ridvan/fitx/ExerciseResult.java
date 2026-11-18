package com.ridvan.fitx;

public class ExerciseResult {

    public final int count;
    public final boolean correctForm;
    public final boolean newRep;
    public final boolean complete;

    public ExerciseResult(
            int count,
            boolean correctForm,
            boolean newRep,
            boolean complete) {

        this.count = count;
        this.correctForm = correctForm;
        this.newRep = newRep;
        this.complete = complete;
    }
}
