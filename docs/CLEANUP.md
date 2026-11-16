# Төслийн цэгцлэлт — 2026-11-06

Устгасан зүйлс:

- Ашиглагдахгүй 3 import, 1 hook import, 2 туслах функц.
- UI-тай холбогдохоо больсон CSV export service, hook-ийн report callback, Dashboard-ийн onReport prop.
- Frontend болон тестээс дуудагддаггүй API client-ийн 16 method, түүний дотор хуучин CSV export.
- Ашиглагдахгүй 9 CSS rule.
- JVM-ийн 2 crash/replay log, Spring Initializr-ийн хуучин HELP.md.

Эмхэлсэн зүйлс:

- Суурь theme, shared style: `ajil/src/styles/index.css`.
- Дэлгэцийн style: `ajil/src/styles/app.css`; import-ийн дарааллыг хадгалсан.
- Deployment, архитектурын баримт: `docs/`; өмнөх аудит: `docs/history/`.
- Root SQL snapshot: `database/snapshots/`.
- Runtime-д багтдаггүй хуучин SQL: `backend/docs/database-reference/`; Maven-ийн хэрэггүй resource exclude тохиргоог хассан.
- Өмнөх DOCX: `backend/docs/reference/`; хуучин ZIP, лого: `release/legacy/`.

Spring bean, controller болон public backend endpoint-уудыг зөвхөн frontend-ээс дуудагдахгүй гэсэн үндэслэлээр устгаагүй. Flyway migration, database volume, upload файл, secret тохиргоо болон одоогийн хэрэглэгчийн өгөгдлийг өөрчлөөгүй.

Баталгаажуулалт:

- Frontend AST шалгалт: ашиглагдахгүй binding 0, дутуу local import 0, app-аас хүрэхгүй production source файл 0.
- `npm test`: 46 тест амжилттай.
- `npm run build`: амжилттай.
- `mvnw.cmd clean test`: 82 тест амжилттай; хуучин compiled class болон build үлдэгдлүүдийг цэвэрлэсэн.
- `mvnw.cmd -DskipTests package`: одоогийн executable JAR-ийг дахин үүсгэсэн.
- Runtime `db/` дотор зөвхөн migration-ууд байна; manual SQL snapshot орохгүй.
- Шинэчилсэн баримт бичгүүдийн local Markdown холбоосууд бүрэн байна.

UI концепц, browser review зургууд `output/` дотор хадгалагдана. `release/` доторх хуучин deployment багцуудыг энэ цэгцлэлтээр шинээр build хийгээгүй.
