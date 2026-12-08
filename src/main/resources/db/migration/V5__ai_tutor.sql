-- AI tutor: chat conversations and their messages, and generated practice sets.

CREATE TABLE `ai_conversation` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `subject_id` bigint NULL,
  `title` varchar(120) NOT NULL,
  `topic` varchar(120) NULL,
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_ai_conversation_user` (`user_id`, `updated_at`),
  CONSTRAINT `fk_ai_conversation_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_ai_conversation_subject` FOREIGN KEY (`subject_id`) REFERENCES `subject` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `ai_message` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `conversation_id` bigint NOT NULL,
  `role` varchar(12) NOT NULL,
  `content` mediumtext NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_ai_message_conversation` (`conversation_id`, `id`),
  CONSTRAINT `fk_ai_message_conversation` FOREIGN KEY (`conversation_id`) REFERENCES `ai_conversation` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `practice_set` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `subject_id` bigint NULL,
  `topic` varchar(120) NOT NULL,
  `difficulty` varchar(10) NOT NULL,
  `question_count` int NOT NULL,
  `correct_count` int NULL,
  `created_at` datetime(6) NOT NULL,
  `completed_at` datetime(6) NULL,
  PRIMARY KEY (`id`),
  KEY `idx_practice_set_user` (`user_id`, `created_at`),
  CONSTRAINT `fk_practice_set_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_practice_set_subject` FOREIGN KEY (`subject_id`) REFERENCES `subject` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `practice_question` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `practice_set_id` bigint NOT NULL,
  `position` int NOT NULL,
  `prompt` mediumtext NOT NULL,
  `options` mediumtext NOT NULL,
  `correct_index` int NOT NULL,
  `explanation` mediumtext NULL,
  `chosen_index` int NULL,
  PRIMARY KEY (`id`),
  KEY `idx_practice_question_set` (`practice_set_id`, `position`),
  CONSTRAINT `fk_practice_question_set` FOREIGN KEY (`practice_set_id`) REFERENCES `practice_set` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
