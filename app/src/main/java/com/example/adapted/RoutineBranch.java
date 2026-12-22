// Adapted from Orbit Assistant 0.8.5.0. SPDX-License-Identifier: MPL-2.0
// Orbit Assistant, MPL-2.0. Modified for Omni: pure span calculation without Android actions.
package com.example.adapted;

public final class RoutineBranch {
    private RoutineBranch() {}
    public static final int MAX_BRANCH_STEPS = 5;
    public static final class Span {
        public final int conditionIndex;
        /** IF path, as a half-open range. */
        public final int trueStart;
        public final int trueEnd;
        /** ELSE path, as a half-open range. Empty when the condition has no ELSE. */
        public final int elseStart;
        public final int elseEnd;
        /** Declared counts, before clamping, so validation can tell short from malformed. */
        public final int declaredTrue;
        public final int declaredElse;

        Span(int conditionIndex, int trueStart, int trueEnd, int elseStart, int elseEnd,
             int declaredTrue, int declaredElse) {
            this.conditionIndex = conditionIndex;
            this.trueStart = trueStart;
            this.trueEnd = trueEnd;
            this.elseStart = elseStart;
            this.elseEnd = elseEnd;
            this.declaredTrue = declaredTrue;
            this.declaredElse = declaredElse;
        }

        public boolean hasElsePath() { return elseEnd > elseStart; }
        public boolean hasTruePath() { return trueEnd > trueStart; }
        /** The first step after the whole branch, where the Routine continues either way. */
        public int continueAt() { return elseEnd; }
        /** Steps covered by either branch, as a half-open range end. */
        public int spanEnd() { return elseEnd; }
    }

    public static Span spanAt(int size, int conditionIndex, int declaredTrue, int declaredElse) {
        int trueStart = Math.min(size, conditionIndex + 1);
        int trueEnd = Math.min(size, trueStart + declaredTrue);
        int elseStart = trueEnd;
        int elseEnd = Math.min(size, elseStart + declaredElse);
        return new Span(conditionIndex, trueStart, trueEnd, elseStart, elseEnd,
                declaredTrue, declaredElse);
    }

}