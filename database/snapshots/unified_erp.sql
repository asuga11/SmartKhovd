-- Unified ERP: complete MySQL 8 installation, schema V25.
-- Run as a database administrator against a NEW, EMPTY database only.
-- No DROP DATABASE or DROP TABLE statements are included.
-- Includes reference data and matching Flyway migration history.
-- No user accounts, passwords, application records or tokens are included.
-- Backend creates the initial administrator from ADMIN_USERNAME/ADMIN_PASSWORD.
SET NAMES utf8mb4;
CREATE DATABASE IF NOT EXISTS unified_erp CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE unified_erp;

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `activity_logs` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `log_type` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `request_id` bigint DEFAULT NULL,
  `job_id` bigint DEFAULT NULL,
  `target_user_id` bigint DEFAULT NULL,
  `user_id` bigint NOT NULL,
  `action` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `old_value` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `new_value` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `comment` text COLLATE utf8mb4_unicode_ci,
  `old_data` json DEFAULT NULL,
  `new_data` json DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `tenant_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_activity_logs_job_id_created_at` (`job_id`,`created_at`),
  KEY `idx_activity_logs_type_target_user` (`log_type`,`target_user_id`),
  KEY `idx_activity_logs_tenant` (`tenant_id`),
  CONSTRAINT `fk_activity_logs_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `ten_tenants` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `auth_tokens` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint DEFAULT NULL,
  `username` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `token_type` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `token_hash` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `jti` varchar(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `user_agent` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `ip_address` varchar(45) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `success` tinyint(1) NOT NULL DEFAULT '0',
  `fail_reason` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `issued_at` datetime(6) DEFAULT NULL,
  `expires_at` datetime(6) DEFAULT NULL,
  `revoked_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_auth_tokens_jti` (`jti`),
  KEY `idx_auth_tokens_user_id` (`user_id`),
  KEY `idx_auth_tokens_expires_at` (`expires_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `departments` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `code` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL,
  `name` varchar(150) COLLATE utf8mb4_unicode_ci NOT NULL,
  `description` text COLLATE utf8mb4_unicode_ci,
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime(6) DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `tenant_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_departments_tenant_code` (`tenant_id`,`code`),
  UNIQUE KEY `uk_departments_tenant_name` (`tenant_id`,`name`),
  KEY `idx_departments_tenant` (`tenant_id`),
  CONSTRAINT `fk_departments_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `ten_tenants` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `flyway_schema_history` (
  `installed_rank` int NOT NULL,
  `version` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `description` varchar(200) COLLATE utf8mb4_unicode_ci NOT NULL,
  `type` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `script` varchar(1000) COLLATE utf8mb4_unicode_ci NOT NULL,
  `checksum` int DEFAULT NULL,
  `installed_by` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL,
  `installed_on` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `execution_time` int NOT NULL,
  `success` tinyint(1) NOT NULL,
  PRIMARY KEY (`installed_rank`),
  KEY `flyway_schema_history_s_idx` (`success`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `iam_invitations` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint NOT NULL,
  `email` varchar(150) COLLATE utf8mb4_unicode_ci NOT NULL,
  `token_hash` char(64) COLLATE utf8mb4_unicode_ci NOT NULL,
  `role_code` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `invited_by` bigint NOT NULL,
  `expires_at` datetime(6) NOT NULL,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'PENDING',
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_iam_invitations_token` (`token_hash`),
  KEY `idx_iam_invitations_tenant` (`tenant_id`),
  KEY `fk_iam_invitations_user` (`invited_by`),
  CONSTRAINT `fk_iam_invitations_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `ten_tenants` (`id`),
  CONSTRAINT `fk_iam_invitations_user` FOREIGN KEY (`invited_by`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `iam_memberships` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `tenant_id` bigint NOT NULL,
  `role` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ACTIVE',
  `joined_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `expires_at` date DEFAULT NULL,
  `department_id` bigint DEFAULT NULL,
  `position` varchar(150) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_iam_memberships_user_tenant` (`user_id`,`tenant_id`),
  KEY `idx_iam_memberships_tenant` (`tenant_id`),
  KEY `fk_membership_department` (`department_id`),
  CONSTRAINT `fk_iam_memberships_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `ten_tenants` (`id`),
  CONSTRAINT `fk_iam_memberships_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `fk_membership_department` FOREIGN KEY (`department_id`) REFERENCES `org_departments` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `iam_permissions` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `code` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL,
  `module_code` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `description` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_iam_permissions_code` (`code`)
) ENGINE=InnoDB AUTO_INCREMENT=13 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `iam_role_permissions` (
  `role_id` bigint NOT NULL,
  `permission_id` bigint NOT NULL,
  PRIMARY KEY (`role_id`,`permission_id`),
  KEY `fk_iam_role_permissions_perm` (`permission_id`),
  CONSTRAINT `fk_iam_role_permissions_perm` FOREIGN KEY (`permission_id`) REFERENCES `iam_permissions` (`id`),
  CONSTRAINT `fk_iam_role_permissions_role` FOREIGN KEY (`role_id`) REFERENCES `iam_roles` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `iam_roles` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint DEFAULT NULL,
  `name` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL,
  `code` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `is_system` tinyint(1) NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_iam_roles_tenant_code` (`tenant_id`,`code`),
  KEY `idx_iam_roles_tenant` (`tenant_id`),
  CONSTRAINT `fk_iam_roles_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `ten_tenants` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=10 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `job_files` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `job_id` bigint DEFAULT NULL,
  `request_id` bigint DEFAULT NULL,
  `file_category` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `original_file_name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `stored_file_name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `file_path` text COLLATE utf8mb4_unicode_ci NOT NULL,
  `file_url` text COLLATE utf8mb4_unicode_ci,
  `file_extension` varchar(10) COLLATE utf8mb4_unicode_ci NOT NULL,
  `mime_type` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL,
  `file_size` bigint NOT NULL,
  `thumbnail_path` text COLLATE utf8mb4_unicode_ci,
  `image_width` int DEFAULT NULL,
  `image_height` int DEFAULT NULL,
  `filter_json` json DEFAULT NULL,
  `uploaded_by` bigint NOT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `tenant_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_job_files_job_id` (`job_id`),
  KEY `idx_job_files_request_id` (`request_id`),
  KEY `idx_job_files_tenant` (`tenant_id`),
  CONSTRAINT `fk_job_files_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `ten_tenants` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `jobs` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `job_code` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL,
  `request_id` bigint DEFAULT NULL,
  `title` varchar(200) COLLATE utf8mb4_unicode_ci NOT NULL,
  `description` text COLLATE utf8mb4_unicode_ci,
  `created_by` bigint NOT NULL,
  `assigned_to` bigint DEFAULT NULL,
  `department_id` bigint DEFAULT NULL,
  `accepted_at` datetime(6) DEFAULT NULL,
  `status` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `is_confirmed` tinyint(1) NOT NULL DEFAULT '0',
  `confirmed_by` bigint DEFAULT NULL,
  `confirmed_at` datetime(6) DEFAULT NULL,
  `due_date` date DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `tenant_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_jobs_tenant_code` (`tenant_id`,`job_code`),
  KEY `idx_jobs_request_id` (`request_id`),
  KEY `idx_jobs_created_by_created_at` (`created_by`,`created_at`),
  KEY `idx_jobs_assigned_to_created_at` (`assigned_to`,`created_at`),
  KEY `idx_jobs_department_id` (`department_id`),
  KEY `idx_jobs_tenant` (`tenant_id`),
  CONSTRAINT `fk_jobs_department` FOREIGN KEY (`department_id`) REFERENCES `departments` (`id`),
  CONSTRAINT `fk_jobs_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `ten_tenants` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mod_modules` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `code` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `name` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL,
  `is_core` tinyint(1) NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_mod_modules_code` (`code`)
) ENGINE=InnoDB AUTO_INCREMENT=8 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mod_tenant_modules` (
  `tenant_id` bigint NOT NULL,
  `module_id` bigint NOT NULL,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ENABLED',
  PRIMARY KEY (`tenant_id`,`module_id`),
  KEY `fk_mod_tenant_modules_module` (`module_id`),
  CONSTRAINT `fk_mod_tenant_modules_module` FOREIGN KEY (`module_id`) REFERENCES `mod_modules` (`id`),
  CONSTRAINT `fk_mod_tenant_modules_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `ten_tenants` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `org_departments` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint NOT NULL,
  `code` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL,
  `name` varchar(150) COLLATE utf8mb4_unicode_ci NOT NULL,
  `description` varchar(2000) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `manager_user_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_org_departments_code` (`tenant_id`,`code`),
  UNIQUE KEY `uk_org_departments_name` (`tenant_id`,`name`),
  KEY `idx_org_departments_manager` (`manager_user_id`),
  CONSTRAINT `fk_org_departments_manager` FOREIGN KEY (`manager_user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `fk_org_departments_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `ten_tenants` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `requests` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `request_code` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL,
  `title` varchar(200) COLLATE utf8mb4_unicode_ci NOT NULL,
  `description` text COLLATE utf8mb4_unicode_ci,
  `requested_by` bigint NOT NULL,
  `department_id` bigint DEFAULT NULL,
  `accepted_by` bigint DEFAULT NULL,
  `status` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `accepted_at` datetime(6) DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `tenant_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_requests_tenant_code` (`tenant_id`,`request_code`),
  KEY `idx_requests_requested_by` (`requested_by`),
  KEY `idx_requests_department_id` (`department_id`),
  KEY `idx_requests_tenant` (`tenant_id`),
  CONSTRAINT `fk_requests_department` FOREIGN KEY (`department_id`) REFERENCES `departments` (`id`),
  CONSTRAINT `fk_requests_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `ten_tenants` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_audit_logs` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint DEFAULT NULL,
  `actor_user_id` bigint DEFAULT NULL,
  `action` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL,
  `resource_type` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL,
  `resource_id` varchar(80) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `details` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  KEY `idx_sys_audit_tenant` (`tenant_id`,`created_at`),
  CONSTRAINT `fk_sys_audit_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `ten_tenants` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ten_club_profiles` (
  `tenant_id` bigint NOT NULL,
  `category` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `description` text COLLATE utf8mb4_unicode_ci,
  `president_user_id` bigint DEFAULT NULL,
  PRIMARY KEY (`tenant_id`),
  KEY `idx_ten_club_president` (`president_user_id`),
  CONSTRAINT `fk_ten_club_president` FOREIGN KEY (`president_user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `fk_ten_club_profile_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `ten_tenants` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ten_organization_profiles` (
  `tenant_id` bigint NOT NULL,
  `registration_number` varchar(80) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `industry` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `address` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `phone` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  PRIMARY KEY (`tenant_id`),
  CONSTRAINT `fk_ten_org_profile_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `ten_tenants` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ten_settings` (
  `tenant_id` bigint NOT NULL,
  `setting_key` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL,
  `setting_value` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  PRIMARY KEY (`tenant_id`,`setting_key`),
  CONSTRAINT `fk_ten_settings_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `ten_tenants` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ten_tenants` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `public_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `name` varchar(150) COLLATE utf8mb4_unicode_ci NOT NULL,
  `slug` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL,
  `type` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `parent_tenant_id` bigint DEFAULT NULL,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ACTIVE',
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `logo_url` varchar(1000) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ten_tenants_public_id` (`public_id`),
  UNIQUE KEY `uk_ten_tenants_slug` (`slug`),
  KEY `idx_ten_tenants_parent` (`parent_tenant_id`),
  CONSTRAINT `fk_ten_tenants_parent` FOREIGN KEY (`parent_tenant_id`) REFERENCES `ten_tenants` (`id`),
  CONSTRAINT `chk_ten_tenants_type` CHECK ((`type` in (_utf8mb4'ORGANIZATION',_utf8mb4'CLUB')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `users` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `username` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL,
  `password_hash` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `full_name` varchar(150) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `email` varchar(150) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `phone` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `role` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `department_id` bigint DEFAULT NULL,
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `last_login_at` datetime(6) DEFAULT NULL,
  `failed_attempts` int NOT NULL DEFAULT '0',
  `locked_until` datetime(6) DEFAULT NULL,
  `created_by` bigint DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_users_username` (`username`),
  KEY `idx_users_department_id` (`department_id`),
  CONSTRAINT `fk_users_department` FOREIGN KEY (`department_id`) REFERENCES `departments` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;



/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

/*!40000 ALTER TABLE `activity_logs` DISABLE KEYS */;
/*!40000 ALTER TABLE `activity_logs` ENABLE KEYS */;

/*!40000 ALTER TABLE `auth_tokens` DISABLE KEYS */;
/*!40000 ALTER TABLE `auth_tokens` ENABLE KEYS */;

/*!40000 ALTER TABLE `departments` DISABLE KEYS */;
/*!40000 ALTER TABLE `departments` ENABLE KEYS */;

/*!40000 ALTER TABLE `flyway_schema_history` DISABLE KEYS */;
INSERT INTO `flyway_schema_history` VALUES (1,'14','create legacy application core','SQL','V14__create_legacy_application_core.sql',1315048035,'manual_install','2026-11-05 11:50:28',341,1),(2,'15','create workspace core','SQL','V15__create_workspace_core.sql',1518916087,'manual_install','2026-11-05 11:50:28',155,1),(3,'16','require workspace logo','SQL','V16__require_workspace_logo.sql',866372803,'manual_install','2026-11-05 11:50:28',57,1),(4,'17','add membership expiry','SQL','V17__add_membership_expiry.sql',-1883176105,'manual_install','2026-11-05 11:50:29',43,1),(5,'18','remove tags','SQL','V18__remove_tags.sql',611191731,'manual_install','2026-11-05 11:50:29',77,1),(6,'19','add tenant scope to legacy tables','SQL','V19__add_tenant_scope_to_legacy_tables.sql',-745449583,'manual_install','2026-11-05 11:50:30',1097,1),(7,'20','create phase1 iam module audit','SQL','V20__create_phase1_iam_module_audit.sql',1443253517,'manual_install','2026-11-05 11:50:30',276,1),(8,'21','separate clubs from organizations','SQL','V21__separate_clubs_from_organizations.sql',615936748,'manual_install','2026-11-05 11:50:30',9,1),(9,'22','create organization departments','SQL','V22__create_organization_departments.sql',-479224908,'manual_install','2026-11-05 11:50:30',39,1),(10,'23','add department manager','SQL','V23__add_department_manager.sql',-1427962090,'manual_install','2026-11-05 11:50:30',140,1),(11,'25','add member employment','SQL','V25__add_member_employment.sql',1002537643,'manual_install','2026-11-05 11:50:30',156,1);
/*!40000 ALTER TABLE `flyway_schema_history` ENABLE KEYS */;

/*!40000 ALTER TABLE `iam_invitations` DISABLE KEYS */;
/*!40000 ALTER TABLE `iam_invitations` ENABLE KEYS */;

/*!40000 ALTER TABLE `iam_memberships` DISABLE KEYS */;
/*!40000 ALTER TABLE `iam_memberships` ENABLE KEYS */;

/*!40000 ALTER TABLE `iam_permissions` DISABLE KEYS */;
INSERT INTO `iam_permissions` VALUES (1,'dashboard.read','CORE','Tenant dashboard'),(2,'membership.read','CORE','List tenant members'),(3,'membership.invite','CORE','Invite tenant members'),(4,'role.read','CORE','List roles'),(5,'role.assign','CORE','Assign role permissions'),(6,'module.read','CORE','View enabled modules'),(7,'module.manage','CORE','Enable or disable modules'),(8,'audit.read','CORE','Read audit logs'),(9,'organization.create','CORE','Create organization workspace'),(10,'club.create','CORE','Create club workspace'),(11,'settings.read','CORE','Read tenant settings'),(12,'settings.write','CORE','Update tenant settings');
/*!40000 ALTER TABLE `iam_permissions` ENABLE KEYS */;

/*!40000 ALTER TABLE `iam_role_permissions` DISABLE KEYS */;
INSERT INTO `iam_role_permissions` VALUES (1,1),(2,1),(3,1),(4,1),(5,1),(6,1),(7,1),(8,1),(9,1),(1,2),(2,2),(3,2),(4,2),(5,2),(6,2),(7,2),(8,2),(9,2),(1,3),(3,3),(4,3),(5,3),(6,3),(1,4),(3,4),(4,4),(5,4),(6,4),(1,5),(3,5),(4,5),(5,5),(6,5),(1,6),(2,6),(3,6),(4,6),(5,6),(6,6),(7,6),(8,6),(9,6),(1,7),(3,7),(4,7),(5,7),(6,7),(1,8),(3,8),(4,8),(5,8),(6,8),(1,9),(3,9),(4,9),(5,9),(6,9),(1,10),(3,10),(4,10),(5,10),(6,10),(1,11),(3,11),(4,11),(5,11),(6,11),(1,12),(3,12),(4,12),(5,12),(6,12);
/*!40000 ALTER TABLE `iam_role_permissions` ENABLE KEYS */;

/*!40000 ALTER TABLE `iam_roles` DISABLE KEYS */;
INSERT INTO `iam_roles` VALUES (1,NULL,'Platform Super Admin','SUPER_ADMIN',1),(2,NULL,'Platform Support','PLATFORM_SUPPORT',1),(3,NULL,'Organization Owner','ORG_OWNER',1),(4,NULL,'Organization Admin','ORG_ADMIN',1),(5,NULL,'Club Owner','CLUB_OWNER',1),(6,NULL,'Club Admin','CLUB_ADMIN',1),(7,NULL,'HR Manager','HR_MANAGER',1),(8,NULL,'Finance Manager','FINANCE_MANAGER',1),(9,NULL,'Member','MEMBER',1);
/*!40000 ALTER TABLE `iam_roles` ENABLE KEYS */;

/*!40000 ALTER TABLE `job_files` DISABLE KEYS */;
/*!40000 ALTER TABLE `job_files` ENABLE KEYS */;

/*!40000 ALTER TABLE `jobs` DISABLE KEYS */;
/*!40000 ALTER TABLE `jobs` ENABLE KEYS */;

/*!40000 ALTER TABLE `mod_modules` DISABLE KEYS */;
INSERT INTO `mod_modules` VALUES (1,'CORE','Core Platform',1),(2,'HR','Human Resources',0),(3,'FINANCE','Finance',0),(4,'PROJECTS','Projects',0),(5,'EVENTS','Events',0),(6,'DOCUMENTS','Documents',0),(7,'INVENTORY','Inventory',0);
/*!40000 ALTER TABLE `mod_modules` ENABLE KEYS */;

/*!40000 ALTER TABLE `mod_tenant_modules` DISABLE KEYS */;
/*!40000 ALTER TABLE `mod_tenant_modules` ENABLE KEYS */;

/*!40000 ALTER TABLE `org_departments` DISABLE KEYS */;
/*!40000 ALTER TABLE `org_departments` ENABLE KEYS */;

/*!40000 ALTER TABLE `requests` DISABLE KEYS */;
/*!40000 ALTER TABLE `requests` ENABLE KEYS */;

/*!40000 ALTER TABLE `sys_audit_logs` DISABLE KEYS */;
/*!40000 ALTER TABLE `sys_audit_logs` ENABLE KEYS */;

/*!40000 ALTER TABLE `ten_club_profiles` DISABLE KEYS */;
/*!40000 ALTER TABLE `ten_club_profiles` ENABLE KEYS */;

/*!40000 ALTER TABLE `ten_organization_profiles` DISABLE KEYS */;
/*!40000 ALTER TABLE `ten_organization_profiles` ENABLE KEYS */;

/*!40000 ALTER TABLE `ten_settings` DISABLE KEYS */;
/*!40000 ALTER TABLE `ten_settings` ENABLE KEYS */;

/*!40000 ALTER TABLE `ten_tenants` DISABLE KEYS */;
/*!40000 ALTER TABLE `ten_tenants` ENABLE KEYS */;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

