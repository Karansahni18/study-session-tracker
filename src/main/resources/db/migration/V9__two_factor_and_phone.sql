-- Two-factor sign-in (authenticator app + recovery codes), verified phone numbers and one-time SMS codes.

ALTER TABLE `users`
  ADD COLUMN `totp_secret_encrypted` varchar(300) NULL,
  ADD COLUMN `totp_enabled` bit(1) NOT NULL DEFAULT b'0',
  ADD COLUMN `totp_last_step` bigint NULL,
  ADD COLUMN `phone_verified` bit(1) NOT NULL DEFAULT b'0';

CREATE TABLE `recovery_code` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `code_hash` varchar(64) NOT NULL,
  `used_at` datetime(6) NULL,
  PRIMARY KEY (`id`),
  KEY `idx_recovery_code_user` (`user_id`),
  CONSTRAINT `fk_recovery_code_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `otp_code` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `phone` varchar(20) NOT NULL,
  `purpose` varchar(20) NOT NULL,
  `code_hash` varchar(64) NOT NULL,
  `attempts` int NOT NULL,
  `expires_at` datetime(6) NOT NULL,
  `used_at` datetime(6) NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_otp_code_phone` (`phone`, `purpose`, `created_at`),
  CONSTRAINT `fk_otp_code_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
