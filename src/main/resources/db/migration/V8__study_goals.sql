-- Each user's optional study targets, in minutes. NULL means no goal set.

ALTER TABLE `users`
  ADD COLUMN `daily_goal_minutes` int NULL,
  ADD COLUMN `weekly_goal_minutes` int NULL;
