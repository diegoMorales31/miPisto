package com.mipisto.service;

/**
 * The browser making the request: the one that stays signed in when the others are signed out.
 *
 * @param rememberMeSeries identifies its "keep me signed in" token; null without one
 */
public record CurrentDevice(String sessionId, String rememberMeSeries) {
}
