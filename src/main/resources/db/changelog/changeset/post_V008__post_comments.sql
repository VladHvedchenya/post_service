CREATE INDEX IF NOT EXISTS idx_comment_post_created_id
    ON comment (post_id, created_at DESC, id DESC);
