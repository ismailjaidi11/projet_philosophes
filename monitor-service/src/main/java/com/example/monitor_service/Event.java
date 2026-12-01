package com.example.monitor_service;

public record Event(int philosopherId, EventType type, long clock) {
}
