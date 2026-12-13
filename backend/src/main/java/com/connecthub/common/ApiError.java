package com.connecthub.common;

import java.util.Map;

public record ApiError(String message, Map<String, String> fieldErrors) {}
