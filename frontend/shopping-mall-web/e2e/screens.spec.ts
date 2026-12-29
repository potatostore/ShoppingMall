import { expect, test, type Page } from "@playwright/test";

// 화면마다 "데이터까지 제대로 나왔을 때만 보이는 글자" 하나를 확인한다. 픽셀 비교는 하지 않는다
const SCREENS = [
    { name: "1-home", path: "/", text: "흑백으로 읽는 겨울", signedIn: false, fullPage: false },
    { name: "2-products", path: "/products", text: "울 블렌드 롱 코트", signedIn: false, fullPage: true },
    { name: "3-product-detail", path: "/products/1", text: "장바구니 담기", signedIn: true, fullPage: true },
    { name: "4-cart", path: "/cart", text: "울 블렌드 롱 코트", signedIn: true, fullPage: true },
    { name: "5-checkout", path: "/order", text: "울 블렌드 롱 코트", signedIn: true, fullPage: true },
    { name: "6-orders", path: "/orders", text: "캐시미어 혼방 라운드넥 니트 스웨터", signedIn: true, fullPage: true },
    { name: "7-login", path: "/login", text: "비밀번호", signedIn: false, fullPage: true },
    { name: "8-signup", path: "/signup", text: "가입하기", signedIn: false, fullPage: true },
];

const VIEWPORTS = [
    { width: 375, height: 812 },
    { width: 1440, height: 900 },
];

// 외부로 나가는 요청은 막는다. 결제창 스크립트만 빈 가짜로 바꾼다
async function stayLocal(page: Page) {
    await page.route("**/*", (route) => {
        const url = new URL(route.request().url());
        if (url.hostname === "localhost" && ["3000", "8080"].includes(url.port)) return route.continue();
        if (url.hostname === "js.tosspayments.com") {
            return route.fulfill({ contentType: "text/javascript", body: "window.TossPayments = () => ({});" });
        }
        return route.abort();
    });
}

for (const viewport of VIEWPORTS) {
    for (const screen of SCREENS) {
        test(`${screen.name} ${viewport.width}px`, async ({ page, context, baseURL }) => {
            const pageErrors: string[] = [];
            page.on("pageerror", (error) => pageErrors.push(error.message));

            await stayLocal(page);
            if (screen.signedIn) {
                await context.addCookies([{ name: "accessToken", value: "fake", url: baseURL! }]);
            }
            // 장바구니에서 고른 상품 (주문서가 읽는 값)
            await page.addInitScript(() => {
                sessionStorage.setItem("checkoutItems", JSON.stringify([{ productId: 1, quantity: 1 }, { productId: 3, quantity: 2 }]));
            });
            await page.setViewportSize(viewport);
            await page.goto(screen.path, { waitUntil: "networkidle" });

            const expected = page.locator("main").getByText(screen.text).filter({ visible: true }).first();
            // 여기서 실패해도 캡처는 남겨야 해서 결과는 아래에서 다시 확인한다
            await expected.waitFor({ timeout: 10_000 }).catch(() => {});
            await page.evaluate(async () => {
                await document.fonts.ready;
                // 아래쪽 지연 로딩 이미지도 캡처에 나오게
                await Promise.all(
                    [...document.images].map((image) => {
                        image.loading = "eager";
                        return image.decode().catch(() => {});
                    })
                );
            });
            await page.screenshot({
                path: `e2e/captures/${screen.name}-${viewport.width}.png`,
                fullPage: screen.fullPage,
                animations: "disabled",
            });

            await expect(expected, `"${screen.text}" 이 보여야 한다`).toBeVisible();
            await expect(page.locator("main [role=alert]"), "오류 안내가 없어야 한다").toHaveCount(0);
            expect(pageErrors, "화면에서 난 스크립트 오류").toEqual([]);

            // mock 주문 시각은 2026-01-01T15:30:00Z. UTC 날짜(01. 01.)가 아니라 한국 시간 날짜(01. 02.)여야 한다
            if (screen.name === "6-orders") {
                const main = page.locator("main");
                await expect(main.getByText("2026. 01. 02.").first(), "한국 시간 날짜가 보여야 한다").toBeVisible();
                await expect(main.getByText("2026. 01. 01."), "UTC 날짜가 보이면 안 된다").toHaveCount(0);
            }
        });
    }
}
