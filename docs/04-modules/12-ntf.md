# 12 · Notifications and communication

Deliver actionable updates without coupling completed financial operations to message delivery.

Discussion 29 · [Delivery, preferences and announcements](notification-design.md) · [Interfaces and verification](service-notification-contracts.md)

[Business objective BR-NTF](../01-product/business-requirements.md) · [Rule RULE-NTF and parameters](../02-requirements/business-rules.md) · [Access and approvals](../02-requirements/authorization-matrix.md) · [SRS](../02-requirements/software-requirements-specification.md)

> Use fixed templates, masked identifiers and authenticated links. Exclude passwords, tokens, full document numbers and confidential investigations. Keep OTP values out of logs and history.

## FR-NTF-01

Provide real-time unread counts, category filters, history, read/unread, mark-all, dismissal and authorized navigation in both portals.

**AC-NTF-01** — Reconnection retrieves missed updates. Dismissal leaves delivery history intact. A link cannot open another customer’s transaction.

## FR-NTF-02

Allow optional preferences and targeted immediate or scheduled OM announcements with audience, branch, priority and expiry.

**AC-NTF-02** — Opting out of optional mail preserves required security, financial and operational messages. An expired announcement disappears.

## FR-NTF-03

Record business events with committed changes, deduplicate delivery per event, recipient and channel, and track status, retries and sanitized errors.

**AC-NTF-03** — A failed email cannot roll back a transfer. Exhausted retries appear for OM review. OTP and expired activation messages cannot be replayed.
