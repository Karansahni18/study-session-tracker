-- Baseline: the schema exactly as Hibernate (ddl-auto=update) had created it
-- before Flyway was introduced.
--
-- A database that already has these tables is marked as "at version 1" by
-- spring.flyway.baseline-on-migrate and this script is skipped. It only runs
-- on a brand new, empty database.

CREATE TABLE `user` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `password` varchar(255) NOT NULL,
  `role` varchar(255) NOT NULL,
  `username` varchar(255) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKsb8bbouer5wak8vyiiy4pf2bx` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `subject` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(255) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FK96a455takm74cb3lol4571d7a` (`user_id`),
  CONSTRAINT `FK96a455takm74cb3lol4571d7a` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `study_session` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `duration_minutes` int NOT NULL,
  `notes` varchar(1000) DEFAULT NULL,
  `session_date` date NOT NULL,
  `topic` varchar(255) NOT NULL,
  `subject_id` bigint NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_session_user_date` (`user_id`,`session_date`),
  KEY `FK31h0ks0vyp4ddnurrdoyn7rvd` (`subject_id`),
  CONSTRAINT `FK31h0ks0vyp4ddnurrdoyn7rvd` FOREIGN KEY (`subject_id`) REFERENCES `subject` (`id`),
  CONSTRAINT `FKsgcf2wbhxa93q2ne7cxorppiw` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
