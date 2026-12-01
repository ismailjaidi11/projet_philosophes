package com.example.philosopher_service;

public record Event(int philosopherId, EventType type, long clock) {
}
