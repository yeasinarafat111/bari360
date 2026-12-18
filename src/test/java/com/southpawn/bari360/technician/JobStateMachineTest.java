package com.southpawn.bari360.technician;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class JobStateMachineTest {

    @Test
    void allowedForwardAndCancelTransitions() {
        assertTrue(JobStateMachine.canTransition(JobStatus.REQUESTED, JobStatus.QUOTED));
        assertTrue(JobStateMachine.canTransition(JobStatus.REQUESTED, JobStatus.CANCELLED));
        assertTrue(JobStateMachine.canTransition(JobStatus.QUOTED, JobStatus.ACCEPTED));
        assertTrue(JobStateMachine.canTransition(JobStatus.QUOTED, JobStatus.CANCELLED));
        assertTrue(JobStateMachine.canTransition(JobStatus.ACCEPTED, JobStatus.STARTED));
        assertTrue(JobStateMachine.canTransition(JobStatus.ACCEPTED, JobStatus.CANCELLED));
        assertTrue(JobStateMachine.canTransition(JobStatus.STARTED, JobStatus.COMPLETED));
        assertTrue(JobStateMachine.canTransition(JobStatus.STARTED, JobStatus.CANCELLED));
        assertTrue(JobStateMachine.canTransition(JobStatus.COMPLETED, JobStatus.CLOSED));
    }

    @Test
    void skipsBackwardAndTerminalTransitionsAreRejected() {
        assertFalse(JobStateMachine.canTransition(JobStatus.REQUESTED, JobStatus.ACCEPTED));
        assertFalse(JobStateMachine.canTransition(JobStatus.REQUESTED, JobStatus.STARTED));
        assertFalse(JobStateMachine.canTransition(JobStatus.QUOTED, JobStatus.STARTED));
        assertFalse(JobStateMachine.canTransition(JobStatus.ACCEPTED, JobStatus.COMPLETED));
        assertFalse(JobStateMachine.canTransition(JobStatus.COMPLETED, JobStatus.CANCELLED));
        assertFalse(JobStateMachine.canTransition(JobStatus.CLOSED, JobStatus.CANCELLED));
        assertFalse(JobStateMachine.canTransition(JobStatus.CANCELLED, JobStatus.REQUESTED));
        assertThrows(IllegalStateException.class,
                () -> JobStateMachine.requireTransition(JobStatus.REQUESTED, JobStatus.CLOSED));
    }
}
