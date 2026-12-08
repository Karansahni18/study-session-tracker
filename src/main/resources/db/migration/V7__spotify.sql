-- A user's linked Spotify account. The refresh token is stored encrypted (AES-256-GCM), never in plain text.

CREATE TABLE `spotify_account` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `spotify_user_id` varchar(100) NOT NULL,
  `display_name` varchar(150) NULL,
  `product` varchar(20) NULL,
  `refresh_token_encrypted` varchar(1000) NOT NULL,
  `connected_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_spotify_account_user` (`user_id`),
  CONSTRAINT `fk_spotify_account_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
