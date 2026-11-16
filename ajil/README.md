# Unified ERP Platform

Байгууллага болон клубийн workspace, гишүүнчлэл, ажил, хүсэлтийг нэг дор удирдах React веб платформ. Нэвтрэх болон email-аар бүртгүүлэх боломжтой.

## Ажиллуулах

1. `npm install`
2. `.env.development`, `.env.production` нь `http://167.86.123.165:8080/api/v1` серверээс API өгөгдөл авна. Frontend ашиглахад локал backend/MySQL асаах шаардлагагүй. Локал backend ашиглах бол `.env.development.local` дотор `VITE_API_URL=http://localhost:8080/api/v1` тохируулна. OpenAPI/Swagger мэдээлэл серверийн `/v3/api-docs` хаягт байна.
3. `npm run dev` — хөгжүүлэлтийн сервер. `http://localhost:5173` хаягаар нээнэ.
4. `npm run build` — production хувилбар.
5. `npm test` — API client-ийн токен шинэчлэлт, session болон workspace-ийн regression тестүүд.

Локал backend-ийн default тохиргоо `localhost`, `127.0.0.1` host болон frontend-ийн `5173`, `5174` origin-ийг зөвшөөрнө. `APP_ALLOWED_HOSTS`, `CORS_ALLOWED_ORIGINS` орчны хувьсагч тохируулсан бол default утгыг орлоно. Backend ажиллуулах зааврыг төслийн үндсэн README-ээс үзнэ. Production frontend зөвхөн тохируулсан серверийн IP дээр ажиллана.

Удирдлага хүсэлтийг зөвшөөрөхдөө хариуцах ажилтныг сонгоно. Зөвшөөрөгдсөн хүсэлт ажлын жагсаалтад холбогдсон ажил болж үүсэх бөгөөд зөвхөн томилогдсон ажилтан ажлыг хүлээн авсны дараа гүйцэтгэлийн төлөвийг өөрчилнө. Энэ эрхийн шалгалтыг backend API мөн баталгаажуулах шаардлагатай.

## Кодын бүтэц

```text
src/
├── components/
│   ├── ui/                  # Нийтэд ашиглах Badge, Field, Icon, Avatar, Stat
│   ├── layout/              # Үндсэн layout, navigation, toast
│   ├── jobs/                # Job form, details, table
│   ├── requests/            # Request form болон хяналтын самбар
│   ├── users/               # Хэрэглэгчийн form болон table
│   └── profile/             # Profile card
├── pages/
│   ├── auth/                # Нэвтрэх
│   ├── shared/              # Олон role ашиглах dashboard
│   └── moderator/           # Нэгж, ангиллын удирдлага
├── routes/                  # AppRouter, role/tab шилжүүлэлт
├── services/                # API client болон auth/job/request/domain service-үүд
├── hooks/                   # App-ийн өгөгдөл, үйлдлийн төлөв
├── utils/                   # Role, navigation, төлөв, брэндийн тогтмол
└── styles/                  # index.css: theme, суурь стиль; app.css: дэлгэцийн загвар
```

Domain компонент, service-үүдийг холбогдох хавтаст бүлэглэсэн. Шинэ дэлгэц, бүрдэл нэмэхдээ тухайн feature-ийн folder дотор байрлуулна.

## Unified ERP Phase 1 foundation

Дээд цэснээс байгууллага, клубээ сонгоно. Workspace үүсгэсэн хэрэглэгч тухайн орчны `ORG_OWNER` эсвэл `CLUB_OWNER` гишүүнчлэлтэй болно. Клуб нь бие даасан нэгж байна.

Хоосон MySQL database-д Flyway V14-өөс эхлэн schema-г өөрөө үүсгэнэ. `schema.sql`-ийг давхар ажиллуулахгүй. Хуучин бүрэн schema-тай, Flyway history-гүй суулгалт baseline 14-өөс үргэлжилнэ.

Ажил, хүсэлт, файл, ангилал болон activity log tenant-аар шүүгдэнэ. Платформ админ **Хэрэглэгч**, бусад эрх бүхий удирдлага **Гишүүд** хэсгийг ашиглана. Нийтийн бүртгэл `MEMBER` эрхтэй; өөрт томилсон ажлаа хүлээн авч гүйцэтгэж болно. Байгууллагын **Хэлтсүүд** нь ажлын **Ангилал**-аас тусдаа бөгөөд хэлтсийн удирдлагыг байгууллагын идэвхтэй гишүүдээс сонгоно.

Одоогийн архитектур, ажиллуулах болон шалгах заавар: [төслийн үндсэн README](../README.md).
