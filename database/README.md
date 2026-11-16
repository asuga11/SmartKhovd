# SQL snapshot

`snapshots/` доторх `tables_only.sql`, `unified_erp.sql` нь өмнөх лавлах snapshot. Эдгээрийг Docker, Spring Boot болон тест автоматаар уншихгүй.

Одоогийн schema-г `backend/src/main/resources/db/migration/mysql/` дахь Flyway migration-ууд удирдана. Snapshot-ийг одоогийн database дээр давхар импортлохгүй.
