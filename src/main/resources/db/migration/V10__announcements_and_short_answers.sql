-- Admin announcements, and short-answer practice questions marked by the AI tutor.

CREATE TABLE `announcement` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `title` varchar(150) NOT NULL,
  `body` varchar(2000) NOT NULL,
  `author_name` varchar(60) NULL,
  `created_at` datetime(6) NOT NULL,
  `expires_at` datetime(6) NULL,
  PRIMARY KEY (`id`),
  KEY `idx_announcement_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE `practice_question`
  ADD COLUMN `question_type` varchar(10) NOT NULL DEFAULT 'MCQ',
  ADD COLUMN `expected_answer` mediumtext NULL,
  ADD COLUMN `answer_text` mediumtext NULL,
  ADD COLUMN `correct` bit(1) NULL,
  ADD COLUMN `feedback` mediumtext NULL;
