package com.eventrelay.serviceb.delivery.dto;

import com.eventrelay.serviceb.delivery.messaging.DeliveryStatusMessage;
import java.util.List;

public record DeliveryCompletionPage(List<DeliveryStatusMessage> items) {}
