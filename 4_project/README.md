# Event Relay

## RabbitMQ DLQ monitoring and recovery

Open RabbitMQ Management at `http://localhost:15672` and inspect the ready-message counts in `event-relay.delivery.dlq` and `event-relay.status.dlq`. Use the RabbitMQ credentials configured for the broker. The Management UI displays queue state; it does not alert automatically. For production, configure external queue-depth monitoring and alerts.

The application's UI replay creates a new delivery for an eligible, permanently failed webhook. It does not read or remove the original RabbitMQ DLQ message. A delivery command whose processing retries are exhausted may still appear as pending; a status message in the DLQ has no direct UI replay action.

To recover a message:

1. Inspect its payload and headers without removing it. Avoid exposing webhook payloads or secrets. Identify whether it is an invalid message, a permanently failed webhook, or a message whose processing retries were exhausted.
2. Fix the underlying problem and check the current delivery state. Status reconciliation or an earlier retry may already have processed the message.
3. For an eligible permanently failed webhook, use the application's UI replay to create a new delivery. Republishing the old command does not restart a delivery already marked `DEAD`.
4. For an exhausted processing retry, use a trusted operator tool to publish the original body and message ID to the appropriate main exchange and routing key: `event-relay.delivery` / `delivery.requested`, or `event-relay.status` / `delivery.completed`. Preserve the original webhook attempt number and other required properties, but remove `x-processing-retry-count` and broker-managed dead-letter headers so the retry starts fresh.
5. Confirm that RabbitMQ accepted and routed the replacement before acknowledging and removing the original DLQ message. A crash between publishing and removal can create duplicates; webhook receivers must use the delivery idempotency key. Do not purge a DLQ as a routine recovery step.

RabbitMQ's default TTL/dead-letter forwarding has its own delivery-safety limitations; publisher confirmation for the initial republish does not guarantee every later dead-letter transfer.
