package com.amalitech.hub.persistence;

public class MemberHasHistoryException extends RuntimeException {

    public MemberHasHistoryException(long memberId, Throwable cause) {
        super("Member " + memberId + " has history and cannot be deleted", cause);
    }
}
