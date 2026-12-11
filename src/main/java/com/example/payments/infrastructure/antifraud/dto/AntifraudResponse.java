package com.example.payments.infrastructure.antifraud.dto;

import com.example.payments.domain.value.AntifraudDecision;

public record AntifraudResponse(AntifraudDecision decision) {
}
