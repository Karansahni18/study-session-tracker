-- Accounts: rename the table (USER is a reserved word in most databases),
-- make role a short code, allow password-less (social) accounts, and add
-- email, profile, status and security columns.
-- Existing rows keep role USER, status ACTIVE and get no email yet.

RENAME TABLE `user` TO `users`;

ALTER TABLE `users`
  MODIFY `username` varchar(50) NOT NULL,
  MODIFY `password` varchar(255) NULL,
  MODIFY `role` varchar(20) NOT NULL,
  ADD COLUMN `email` varchar(254) NULL,
  ADD COLUMN `email_verified` bit(1) NOT NULL DEFAULT b'0',
  ADD COLUMN `display_name` varchar(60) NULL,
  ADD COLUMN `user_type` varchar(20) NULL,
  ADD COLUMN `status` varchar(20) NOT NULL DEFAULT 'ACTIVE',
  ADD COLUMN `timezone` varchar(64) NOT NULL DEFAULT 'UTC',
  ADD COLUMN `token_version` int NOT NULL DEFAULT 0,
  ADD COLUMN `failed_login_count` int NOT NULL DEFAULT 0,
  ADD COLUMN `locked_until` datetime(6) NULL,
  ADD COLUMN `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  ADD COLUMN `last_login_at` datetime(6) NULL,
  ADD UNIQUE KEY `uk_users_email` (`email`);
