package com.mipisto.service;

/**
 * Slows down password guessing: after 5 wrong passwords in a row there is a wait, which doubles with each
 * further one up to a minute. It is one count for the whole app, because through Tailscale every device
 * arrives from the same address. Browsers already signed in are not affected.
 */
public interface LoginAttemptService {

    /**
     * Asks to check a password. The attempt counts as wrong until {@link #succeeded()}, so attempts sent at
     * the same time cannot all get in before the first answer.
     *
     * @return false when it has to wait; the password must then not be checked
     */
    boolean tryAttempt();

    /** The password was right: forget the wrong ones. */
    void succeeded();

    /** Seconds until the next attempt is allowed; 0 when it is now. */
    long secondsToWait();
}
