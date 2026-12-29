-- The feed and the bell's unread count both filter by recipient, newest first.
create index concurrently if not exists ix_notification_recipient_created_at
    on notification (recipient_id, created_at desc);
create index concurrently if not exists ix_notification_unread
    on notification (recipient_id, created_at desc) where read_at is null;
