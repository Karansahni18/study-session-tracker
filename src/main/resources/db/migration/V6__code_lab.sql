-- Code Lab: problems with test cases, submissions, and each user's Codeforces handle.

ALTER TABLE `users` ADD COLUMN `codeforces_handle` varchar(40) NULL;

CREATE TABLE `problem` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `slug` varchar(80) NOT NULL,
  `title` varchar(150) NOT NULL,
  `difficulty` varchar(10) NOT NULL,
  `category` varchar(10) NOT NULL,
  `tags` varchar(200) NULL,
  `statement` mediumtext NOT NULL,
  `published` bit(1) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_problem_slug` (`slug`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `problem_test_case` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `problem_id` bigint NOT NULL,
  `position` int NOT NULL,
  `input` mediumtext NOT NULL,
  `expected_output` mediumtext NOT NULL,
  `sample` bit(1) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_test_case_problem` (`problem_id`, `position`),
  CONSTRAINT `fk_test_case_problem` FOREIGN KEY (`problem_id`) REFERENCES `problem` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `submission` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `problem_id` bigint NOT NULL,
  `language` varchar(20) NOT NULL,
  `code` mediumtext NOT NULL,
  `verdict` varchar(20) NOT NULL,
  `passed_count` int NOT NULL,
  `total_count` int NOT NULL,
  `runtime_ms` int NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_submission_user_problem` (`user_id`, `problem_id`, `created_at`),
  CONSTRAINT `fk_submission_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_submission_problem` FOREIGN KEY (`problem_id`) REFERENCES `problem` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
