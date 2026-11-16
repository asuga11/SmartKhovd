# React Native Expo аппын ERP API

Android, iOS аппын production API хаяг нь `https://erp.smartkhovd.mn/api/v1`. Доорх endpoint-ууд энэ хаягаас эхэлнэ.

## Expo Web хөгжүүлэлт

Хөтөч дээр `http://localhost:8081`-ээс ажиллуулах үед backend-ийн `CORS_ALLOWED_ORIGINS` жагсаалтад `http://localhost:8081`-ийг нэмнэ. Одоо зөвшөөрсөн хаягуудыг жагсаалтад үлдээж, origin бүрийг таслалаар тусгаарлана. Жишээ нь `CORS_ALLOWED_ORIGINS=https://erp.smartkhovd.mn,http://localhost:8081`. Origin-д төгсгөлийн `/` оруулахгүй.

Сервер systemd ашиглаж байвал `/etc/systemd/system/backend.service.d/99-erp-domain.conf` дахь `Environment="CORS_ALLOWED_ORIGINS=..."` мөрийг шинэчилж, `sudo systemctl daemon-reload`, `sudo systemctl restart backend.service` ажиллуулна. JAR дахин build хийх шаардлагагүй.

```bash
curl -i -X OPTIONS 'https://erp.smartkhovd.mn/api/v1/auth/erp/login' \
  -H 'Origin: http://localhost:8081' \
  -H 'Access-Control-Request-Method: POST' \
  -H 'Access-Control-Request-Headers: content-type'
```

Хариунд `Access-Control-Allow-Origin: http://localhost:8081` байвал Expo Web дээр нэвтрэхээ дахин оролдоно. Expo Web-ийг өөр домэйнд байршуулбал тэр домэйны origin-ийг нэмнэ.

## Нэвтрэх ба байгууллага сонгох

| Дараалал | Хүсэлт | Ашиглах өгөгдөл |
|---|---|---|
| 1 | `POST /auth/erp/login` | JSON body `{"username":"...","password":"..."}`. Хариуны `data` дотор `accessToken`, `refreshToken`, `user` ирнэ. |
| 2 | `GET /auth/workspaces` | `Authorization: Bearer <accessToken>`. Хариуны `data` нь хэрэглэгчийн идэвхтэй байгууллага, клубийн жагсаалт. |
| 3 | `POST /auth/switch-workspace` | Bearer token болон `{"tenantId":123}` body. Сонгосон нэгжийн эрхийг сервер шалгана. Дараагийн хүсэлтүүдэд буцаасан `data.id`-г ашиглана. |

`moduleCodes`-оор тухайн нэгжид идэвхтэй цэсийг харуулна. `workRole` нь сонгосон нэгжийн ажлын эрх, `role` нь гишүүнчлэлийн эрх. Хэрэглэгчид идэвхтэй нэгж байхгүй бол жагсаалт хоосон ирнэ.

Хамгаалалттай хүсэлт бүрд `Authorization: Bearer <accessToken>` илгээнэ. `/jobs`, `/requests`, `/notifications` зэрэг нэгжээр тусгаарлагдсан хүсэлтэд `X-Workspace-ID: 123` нэмнэ. `/workspaces/{workspaceId}/...` замд байгууллагын ID URL-д орно.

## Аппад харуулах өгөгдөл

| Хүсэлт | Өгөгдөл |
|---|---|
| `GET /auth/me` | Нэвтэрсэн хэрэглэгчийн профайл |
| `GET /jobs/my` | Өөрт томилогдсон болон өөрийн үүсгэсэн ажил. `JOBS` шаардлагатай. |
| `GET /requests` | Хэрэглэгчийн эрхэд харагдах хүсэлтүүд. `REQUESTS` шаардлагатай. |
| `GET /notifications?limit=30` | Тухайн хэрэглэгчийн мэдэгдэл |
| `GET /workspaces/{workspaceId}/departments` | Байгууллагын хэлтсүүд. `DEPARTMENTS` шаардлагатай. |
| `GET /workspaces/{workspaceId}/meetings` | Хурлууд, өөрийн QR ирц болон хөтлөгчийн ID. `MEETINGS` шаардлагатай. |
| `GET /workspaces/{workspaceId}/meetings/{id}/minutes` | Хурлын тэмдэглэл. Тухайн хурлын хөтлөгч болон удирдах эрхтэй хэрэглэгч хандана. |

Хурлын тэмдэглэлийн `entries` мөр бүрд асуудал хөндсөн хүн `speakerId`, хэлсэн зүйл `discussion`, хариултууд `replies` талбарт ирнэ. `replies` нь `[{ "responderId": 42, "text": "Баасан гарагт дуусгана." }]` хэлбэртэй бөгөөд оруулсан дарааллаар буцна. Хөтлөгч `PUT /workspaces/{workspaceId}/meetings/{id}/minutes` хүсэлтэд `revision`, `entries` болон мөр бүрийн `replies` массивыг илгээнэ. Хариултгүй мөрд `"replies": []` хэрэглэнэ.

Хариулт нэмэх товчийг `data.maxRepliesPerEntry` эерэг утгатай үед идэвхжүүлнэ. Бүх тэмдэглэл, хариултыг устгах үйлдлийг хэрэглэгч баталгаажуулсны дараа тухайн `revision`-той хамт `"entries": [], "clearEntries": true` илгээнэ. Сервер хариулттай хурлын тэмдэглэл дээр `clearEntries`-гүй хоосон жагсаалт эсвэл `replies` талбар орхисон хүсэлтэд `400` буцаана.

Ихэнх JSON хариу `{ "success": true, "message": "OK", "data": ... }` хэлбэртэй. Апп `data` талбарыг ашиглана. Жишээ нь сонгосон нэгжийн хурлуудыг авахдаа:

```ts
const response = await fetch(
  `https://erp.smartkhovd.mn/api/v1/workspaces/${workspaceId}/meetings`,
  { headers: { Authorization: `Bearer ${accessToken}`, Accept: 'application/json' } },
);
const result = await response.json().catch(() => null);
if (!response.ok || result?.success !== true) {
  throw new Error(result?.message ?? `HTTP ${response.status}`);
}
const meetings = result.data;
```

## Хурлын санал хураалт

[Санал хураалтын хүсэлт, JSON хариу, алдаа болон туршилтын дэлгэрэнгүй заавар](MOBILE_POLLS_API.md)

Суурь зам нь `/workspaces/{workspaceId}/meetings/{meetingId}/polls`. Хүсэлт бүрд Bearer token илгээнэ.

| Хүсэлт | Үр дүн |
|---|---|
| `GET` суурь зам | `data.attended` нь өөрийн QR ирц, `data.items` нь санал хураалтууд. Мөр бүрд `id`, `question`, `closed`, `myOption`, `options` ирнэ. Сонголт бүр `number`, `label`, `votes`-той. |
| `POST` суурь зам | Хурлын удирдлага `{"question":"Төлөвлөгөөг батлах уу?","options":["Зөвшөөрнө","Татгалзана"]}` илгээнэ. Амжилттай хариуны `data` нь санал хураалтын ID. |
| `POST /{pollId}/vote` | QR ирцтэй идэвхтэй гишүүн `{"optionNumber":1}` илгээнэ. Ижил саналыг давтан илгээхэд `200`, саналаа солих эсвэл хаагдсан санал хураалтад шинээр санал өгөхөд `409` буцаана. |
| `POST /{pollId}/close` | Хурлын удирдлага санал хураалтыг хаана. |

## QR ирц

Хурлын QR холбоос `https://erp.smartkhovd.mn/app.html#erp/meetings/{workspaceId}/{meetingId}/{token}` хэлбэртэй. Апп өөрийн QR уншигчтай бол домэйн, замыг шалгаад эдгээр гурван утгыг салгаж авна.

1. `POST /workspaces/{workspaceId}/meetings/{meetingId}/attendance/preview` рүү `{"token":"..."}` илгээж, хурлын мэдээлэл болон өөрийн бүртгэгдсэн ирцийг харуулна.
2. Хэрэглэгч баталгаажуулахад ижил body-г `POST /workspaces/{workspaceId}/meetings/{meetingId}/attendance/check-in` рүү илгээнэ. Амжилттай хариуны `data.checkedInAt` нь ирцийн цаг.

Хоёр хүсэлтэд Bearer token хэрэгтэй. Хугацаа дууссан эсвэл хаасан бүртгэлд сервер `409` буцаана.

## Сесс шинэчлэх

- Хамгаалалттай хүсэлт `401` буцаавал `POST /auth/refresh` рүү `{"refreshToken":"..."}` илгээнэ. Хариуны шинэ token хосыг хадгалаад анхны хүсэлтийг нэг удаа давтана. Зэрэг ирсэн `401` хариунуудад нэг refresh хүсэлтийн үр дүнг хуваалцана.
- Refresh token хүчингүй бол хэрэглэгчийг дахин нэвтрүүлнэ. `403` үед байгууллагын гишүүнчлэл, идэвхтэй сервис эсвэл үйлдлийн эрхийг шалгана.
- Expo апп дээр refresh token-ыг төхөөрөмжийн хамгаалалттай санах ойд хадгална. [Expo SecureStore](https://docs.expo.dev/versions/latest/sdk/securestore/)
- Одоогийн `POST /auth/logout` нь тухайн хэрэглэгчийн бүх төхөөрөмжийн сессийг цуцална.

Эхний холболтыг ERP-ийн туршилтын хэрэглэгчээр нэвтэрч, байгууллага сонгоод `/jobs/my` эсвэл `/workspaces/{workspaceId}/meetings`-ээс `200` болон `data` массив ирж байгаагаар шалгана.

## Android, iOS push мэдэгдэл

Backend-ийг шинэ JAR-аар асаахад V35 migration төхөөрөмжийн бүртгэл, илгээх дарааллын хүснэгтүүдийг үүсгэнэ. Серверийн backend үйлчилгээний орчинд `EXPO_PUSH_ENABLED=true` тохируулж дахин асаана. Expo project дээр enhanced push security идэвхтэй бол `EXPO_PUSH_ACCESS_TOKEN`-ыг серверийн нууц орчны хувьсагчаар өгнө. Expo/EAS-д Android FCM v1 болон iOS APNs credentials тохируулна. [Expo push тохиргоо](https://docs.expo.dev/push-notifications/push-notifications-setup/)

### Төхөөрөмж бүртгэх

Нэвтэрсний дараа `POST /notifications/devices` рүү Bearer token болон JSON body илгээнэ. `X-Workspace-ID` шаардлагагүй.

```json
{
  "installationId": "6a094d8d-c33b-43e3-a25e-5819d4ba8984",
  "projectId": "dc76ed6a-0604-4f11-b274-c9148203cdd8",
  "expoPushToken": "ExponentPushToken[example-token]",
  "platform": "android"
}
```

`installationId` нь аппын суулгалтад нэг удаа үүсгэж хадгалсан UUID, `projectId` нь аппын EAS project UUID байна. `platform` утга `android` эсвэл `ios`. Нэвтрэх болон token солигдох үед ижил installation ID-гаар бүртгэлийг шинэчилнэ. Амжилттай хариу `200` бөгөөд `data.registered=true`. Буруу талбарт `400`, нэвтрэлтгүй үед `401`, платформын админд `403` буцаана. Зэрэгцээ бүртгэлээс `409` ирвэл хүсэлтийг давтаж болно.

`DELETE /notifications/devices/{installationId}` нь Bearer token эзэмшигчийн тухайн суулгалтын бүртгэлийг идэвхгүй болгоно. Давтан дуудахад `200` буцаана. `/auth/logout` болон `/auth/logout-all` нь хэрэглэгчийн бүх төхөөрөмжийн push бүртгэлийг цуцална.

### Мэдэгдэл хүлээн авах

Android апп `erp-updates` notification channel үүсгэнэ. Payload-ийн `data` дотор `source: "smartkhovd"` болон string төрлийн `notificationId`, `userId`, `workspaceId`, `resourceType`, `resourceId` байна. `resourceType` нь `JOB`, `REQUEST`, `MEETING`. `badge` нь тухайн байгууллагын уншаагүй мэдэгдлийн тоо. Хэрэглэгч мэдэгдэл дарахад апп одоо нэвтэрсэн хэрэглэгч, байгууллагын эрхийг шалгаад `PATCH /notifications/{notificationId}/read` дуудна. Дараа нь холбогдох дэлгэц эсвэл inbox нээнэ.

Ажил, хүсэлт, шинэ хурал болон хугацааны сануулгын push нь inbox-той хамт хадгалагдаж, transaction амжилттай дууссаны дараа Expo руу илгээгдэнэ. Сервер ticket, receipt шалгаж, түр алдааг давтан оролдож, `DeviceNotRegistered` болсон token-ыг идэвхгүй болгоно. Тодорхойгүй сүлжээний алдааны дараа Expo нэг мэдэгдлийг давтан хүлээж авч болдог тул апп `notificationId`-г давхардал танихад ашиглаж болно. [Expo илгээх API ба receipt](https://docs.expo.dev/push-notifications/sending-notifications/)

Expo багийн project ID, package/bundle ID болон platform credential-ийг тохируулсны дараа бодит төхөөрөмжийн development эсвэл release build дээр аппыг background-д оруулж, шинэ ажил томилох эсвэл шинэ хурал үүсгэж шалгана. [Expo мэдэгдэл хүлээн авах](https://docs.expo.dev/push-notifications/receiving-notifications/)
