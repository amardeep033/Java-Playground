package com.eventrelay.serviceb.delivery.dto;

import com.eventrelay.serviceb.delivery.messaging.DeliveryCommand;
import java.util.UUID;

public record DeliveryRecord(
        UUID id, DeliveryCommand command, String status, int attempts, long sequence) {}
