-- Task checklist, completion history, in-app notifications, the reminder send log,
-- and each user's notification preferences.

ALTER TABLE `users`
  ADD COLUMN `phone` varchar(20) NULL,
  ADD COLUMN `notify_email` bit(1) NOT NULL DEFAULT b'1',
  ADD COLUMN `notify_in_app` bit(1) NOT NULL DEFAULT b'1',
  ADD COLUMN `notify_sms` bit(1) NOT NULL DEFAULT b'0',
  ADD COLUMN `notify_whatsapp` bit(1) NOT NULL DEFAULT b'0',
  ADD COLUMN `quiet_start` time NULL,
  ADD COLUMN `quiet_end` time NULL;

CREATE TABLE `task` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `subject_id` bigint NULL,
  `title` varchar(120) NOT NULL,
  `notes` varchar(500) NULL,
  `auto_reset` bit(1) NOT NULL,
  `repeat_days` varchar(20) NULL,
  `due_date` date NULL,
  `due_time` time NULL,
  `reminder_enabled` bit(1) NOT NULL,
  `sort_order` int NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_task_user` (`user_id`, `sort_order`),
  CONSTRAINT `fk_task_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_task_subject` FOREIGN KEY (`subject_id`) REFERENCES `subject` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `task_completion` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `task_id` bigint NOT NULL,
  `completed_on` date NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_task_completion_day` (`task_id`, `completed_on`),
  CONSTRAINT `fk_completion_task` FOREIGN KEY (`task_id`) REFERENCES `task` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `notification` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `type` varchar(30) NOT NULL,
  `title` varchar(150) NOT NULL,
  `body` varchar(500) NULL,
  `link` varchar(200) NULL,
  `read_at` datetime(6) NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_notification_user` (`user_id`, `created_at`),
  CONSTRAINT `fk_notification_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `notification_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `task_id` bigint NOT NULL,
  `channel` varchar(20) NOT NULL,
  `for_date` date NOT NULL,
  `sent_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_notification_log_once` (`task_id`, `for_date`, `channel`),
  CONSTRAINT `fk_notification_log_task` FOREIGN KEY (`task_id`) REFERENCES `task` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
