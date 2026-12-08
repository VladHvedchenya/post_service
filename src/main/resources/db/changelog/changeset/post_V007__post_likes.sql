CREATE UNIQUE INDEX IF NOT EXISTS uq_likes_post_user
    ON likes (post_id, user_id)
    WHERE post_id IS NOT NULL AND comment_id IS NULL;
