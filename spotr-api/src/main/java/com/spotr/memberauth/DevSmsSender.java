package com.spotr.memberauth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.spotr.common.PhoneNumbers;

/**
 * Development stand-in for a real SMS provider: writes the message to the API log, with the phone masked.
 * shortcut: the code itself is printed so you can sign in locally; replace with a real provider before launch.
 */
@Component
class DevSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(DevSmsSender.class);

    @Override
    public void send(String phoneE164, String message) {
        log.warn("[dev sms] to {}: {}", PhoneNumbers.mask(phoneE164), message);
    }
}
