package com.dsh.cip;

import java.io.IOException;

/**
 * A CIP / EtherNet/IP protocol or device error with a human-readable Chinese message.
 */
public class CipException extends IOException {
    public final int generalStatus;

    public CipException(String message) {
        this(message, -1);
    }

    public CipException(String message, int generalStatus) {
        super(message);
        this.generalStatus = generalStatus;
    }

    public CipException(String message, Throwable cause) {
        super(message, cause);
        this.generalStatus = -1;
    }
}
