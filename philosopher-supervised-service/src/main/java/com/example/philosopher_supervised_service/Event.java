package com.example.philosopher_supervised_service;

public record Event(int philosopherId, EventType type, long clock) {
}
