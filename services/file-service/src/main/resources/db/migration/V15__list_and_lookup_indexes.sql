-- Shared-with-me and favorites page by (created_at, id), recent files take the newest rows, and sign-up
-- looks up unclaimed invites by email.
create index concurrently if not exists ix_file_share_grantee_created_at
    on file_share (shared_with_user_id, created_at desc, id desc);
create index concurrently if not exists ix_file_share_pending_email
    on file_share (grantee_email) where shared_with_user_id is null;
create index concurrently if not exists ix_file_access_user_accessed_at
    on file_access (user_id, accessed_at desc);
create index concurrently if not exists ix_file_favorite_user_created_at
    on file_favorite (user_id, created_at desc, id desc);
