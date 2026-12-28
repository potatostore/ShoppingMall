## 화면 캡처

백엔드 없이 화면 8개(첫 화면, 상품 목록, 상품 상세, 장바구니, 주문서, 주문 내역, 로그인, 회원가입)를 375px·1440px 로 찍는다.
가짜 API(`e2e/mock-api.mjs`)를 쓰고, 화면마다 보여야 할 글자가 없으면 실패한다. 픽셀 비교는 하지 않는다.

PR 에서: 프론트를 바꾸면 `screen-capture` 검사가 돈다. 검사 화면 아래의 Artifacts 에서 `screens` 를 내려받는다 (7일 보관).

내 PC 에서: 백엔드(8080)와 프론트 서버(3000)를 끈 뒤 실행한다. 결과는 `e2e/captures/`.

```bash
npm run build
npm run capture              # 설치된 Edge 를 쓴다
PW_CHANNEL=chrome npm run capture   # Chrome 을 쓸 때
```

화면이 새 API 를 부르기 시작하면 `e2e/mock-api.mjs` 에 응답을 추가한다.
