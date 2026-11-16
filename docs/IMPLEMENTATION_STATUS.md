# Сайжруулалтын хэрэгжилт

Огноо: 2026-11-07. Локал эх кодын өөрчлөлт; production серверт deploy хийгээгүй.

Эцсийн frontend баталгаажуулалт: 78/78 тест, production build амжилттай. Өмнөх Java 21 backend full verify 107 тесттэй package амжилттай; нэмэлт race regression-тай full test 108/108, 0 failure/error/skipped байсан. MembersPage-ийн энэ өөрчлөлтөд `MemberLeadershipTest` 3/3 тестийг нэмж ажиллуулсан: байгууллага/клубийн owner/admin/director гэсэн 6 хувилбарын CRUD, энгийн/гадаад/идэвхгүй/хугацаа дууссан гишүүний хориг болон MEMBERS хаалттай үеийг шалгасан. Query тестүүд 30 ажилд 3-аас, 30 хүсэлтэд файл/сэтгэгдэл/хэрэглэгчтэй нь 6-аас ихгүй SQL query гэдгийг баталсан.

Нэмэлт хэрэгжилт: мэдэгдэл, ажлын хугацааны сануулга, CSV тайлан экспорт API/өгөгдлийн сан/ERP дэлгэцтэй холбогдсон. V29 migration, transaction/tenant/recipient/feature хамгаалалт болон шинэ тестүүд нэмэгдсэн. Тусгаарласан локал demo дээр нэвтрэх, 4 мэдэгдэл/сануулга харах, ажил нээхэд unread 4→3 болох, CSV татах урсгалыг браузераар баталсан. Дэлгэрэнгүй: [SUPPORT_SERVICES.md](SUPPORT_SERVICES.md).

| Шат | Хэрэгжилт | Үлдсэн баталгаажуулалт / ажил |
|---|---|---|
| 1. API, тест, CI | Production same-origin API, HTTPS/explicit URL/LAN тестүүд, Docker build default, host алдааны зөв хаяг, frontend/backend/MySQL CI, commit-аар нэрлэсэн artifact | GitHub дээр workflow ажиллуулах, repository settings-д required checks идэвхжүүлэх |
| 2. MySQL ба backup | Fresh install, legacy baseline upgrade, data preservation, tenant FK, V28 role backfill, schema validation; DB+uploads backup/restore скрипт, corruption/nonempty-target/failure-recovery хамгаалалт; read-only tenant review SQL | MySQL 8.4 CI, бодит Docker backup/restore drill, off-host scheduling/encryption, production өгөгдлийн эзэмшигчээр tenant харьяалал батлах |
| 3. Workspace эрх | Хэрэглэгчийн зөвшөөрсөн тусдаа work_role, V28 migration, гишүүний form/API, scoped HTTP эрх, upload/management эрх, цэс; cross-workspace/expiry/downgrade тестүүд | Бодит browser болон deployment smoke шалгалт |
| 4. Гүйцэтгэл | Ажил болон хүсэлтийн хэрэглэгчдийг 500-аар batch уншина; ангиллыг entity graph-оор, хүсэлтийн файл/сэтгэгдлийг tenant-scoped batch query-ээр авна; integration тестүүд query тоо болон өгөгдлийн бүрэн/тусгаарлагдсан байдлыг шалгана | Серверийн pagination + frontend paging, summary aggregation, index/10,000 мөрийн latency хэмжилт |
| 5. Нэвтрэлт/deployment | Same-origin API болон Compose-ийн дотоод backend нь суурь болсон | TLS topology/certificate, rate limit, session cookie хувилбарын хэрэгжилт ба CSRF/CORS тест |
| 6. Frontend | Workspace identity, эрхийн тайлбар, хүсэлт зөвшөөрөх нэг API урсгал, ажилд хавсралт/түүхийн partial error + дахин ачаалах төлөв | Том component/hook задлах, өргөн browser E2E/mobile/keyboard шалгалт |
| 7. Хяналт/release | CI artifact/test-report хадгалалт нэмсэн | Metrics/alert, dependency scan, бүрэн release manifest/smoke/rollback дасгал |

MembersPage: клуб/байгууллагын сонгосон membership/work role болон MEMBERS тохиргоонд суурилсан хандалтын helper-г хуудас, route, цэсэнд холбосон. Гаднаас ирсэн `canInvite` flag эрх олгохгүй. Клубийн форм/эрхийн label/хасах тайлбарыг зөв болгосон. Хэлтсийн жагсаалт ачаалах алдаа нь гишүүдийн жагсаалт, нэмэх/засах/хасахыг бүхэлд нь хаахгүй; хэлтсийн сонголтыг түгжиж одоогийн харьяаллыг хадгална. Frontend тестүүд хуудсын эрх болон partial-load хувилбаруудыг хамарсан. Backend шинэ тестийн лог: `backend/target/member-leadership-tests.log`.

Шалгалтын дэлгэрэнгүйг backend `target/verification.log`, frontend тест/build output болон `output/backup-script-test-*` fixture нотолгоонд хадгална. Эдгээр generated материал source control-д орохгүй. MySQL шалгалтыг production DB_URL-ээс тусгаарласан localhost:13316 MySQL 8.0.45 instance дээр ажиллуулсан; CI нь MySQL 8.4 ашиглахаар бэлтгэгдсэн. Docker fixture тест нь жинхэнэ backup/restore drill-ийг орлохгүй.

Нэмэлт найдвартай байдал: хүсэлт зөвшөөрөх, ажил үүсгэх/дахин ашиглах, томилох, мэдэгдэл хадгалах нь нэг transaction-д орсон. Хүчин төгөлдөр бус томилолт rollback болно; зөвшөөрөх/татгалзах зэрэгцсэн үед татгалзсан хүсэлтэд шинэ ажил үлдэхгүй. Зөвшөөрлийн хариу `linkedJob`-той тул frontend тусдаа ажил үүсгэх дуудлага хийхгүй. Хуучин body-гүй API хадгалагдсан. Локал MySQL дээр HTTP smoke шалгалтаар ACCEPTED, зөв ажилтан/тайлбар, нэг холбоотой ажил, давтан зөвшөөрөл 409 гэдгийг баталсан; backend UP, frontend 200.

Ажлын хавсралт/түүхийн аль нэг таталт унахад амжилттай хэсэг харагдаж, алдаатай хэсгийг хоосон өгөгдлөөс ялгаж, `Дахин ачаалах` боломж өгнө. Өмнөх workspace-ийн зөвшөөрлийн хариу шинэ workspace-д ажил нэмэхгүйг frontend тестээр баталсан. Шинэ build-ийг локал demo дээр дахин асаасан. Тестийн шинэ лог: `backend/target/improvements-tests.log`.

Дараагийн хэрэгжүүлэх багц: 4-р шатны серверийн pagination болон summary API-г frontend хүснэгт/тайлантай хамт нэвтрүүлэх. Одоогийн бүх мөр буцаадаг endpoint-уудыг summary/тайланг шинэчлэхээс өмнө шууд хязгаарлавал тооллого дутуу болох тул энэ өөрчлөлтийг тусдаа бүрэн урсгалаар хийх шаардлагатай.
