package com.spotr.memberauth;

/**
 * Sends a text message. The one interface allowed ahead of time (ARCHITECTURE.md §6): the real provider (and India's
 * DLT registration) is decided later, and only a new implementation of this is needed then.
 */
public interface SmsSender {

    void send(String phoneE164, String message);
}
