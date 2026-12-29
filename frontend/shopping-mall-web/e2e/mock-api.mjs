// 화면 캡처용 가짜 API. 백엔드 없이 화면 8개를 채운다.
// 값은 모두 지어낸 것이다. 실제 이름·주소·전화번호·키를 넣지 않는다.
import { createServer } from "node:http";

const PORT = 8080; // 프론트의 API 기본 주소(src/lib/api.ts)와 같은 포트
const WEB_ORIGIN = "http://localhost:3000";

const PRODUCTS = [
    "울 블렌드 롱 코트",
    "코튼 옥스퍼드 셔츠",
    "캐시미어 혼방 라운드넥 니트 스웨터",
    "와이드 핏 데님 팬츠",
    "램스울 머플러",
    "미니멀 레더 더비 슈즈",
    "라이트 다운 패딩 조끼",
    "린넨 셋업 재킷",
].map((name, index) => ({
    productId: index + 1,
    name,
    price: 39000 + index * 21000,
    stock: index === 4 ? 0 : 10, // 품절 표시도 한 칸 보이게
    productDetailResponseDTOList: [{ detail: "예시 상품 설명입니다." }],
}));

const orderItem = (productId, quantity) => ({
    productId,
    productName: PRODUCTS[productId - 1].name,
    curOrderItemPrice: PRODUCTS[productId - 1].price,
    quantity,
    totalOrderItemPrice: PRODUCTS[productId - 1].price * quantity,
});

const ADDRESS = {
    addressId: 1,
    label: "집",
    recipientName: "홍길동",
    phoneNumber: "01000000000",
    zipCode: "00000",
    address1: "서울특별시 가짜구 예시로 1",
    address2: "101동 101호",
    isDefault: true,
};

const order = (orderId, orderStatus, items, shippingInfo) => ({
    orderId,
    orderUid: 1000000000000 + orderId,
    orderStatus,
    // UTC 자정 경계: UTC 로는 2026. 01. 01. 이고 한국 시간(+9시간)으로는 2026. 01. 02. 00:30
    createdAt: "2026-01-01T15:30:00Z",
    totalOrderPrice: items.reduce((sum, item) => sum + item.totalOrderItemPrice, 0),
    orderItemResponseDTOList: items,
    shippingInfo,
});

const ORDERS = [
    order(3, "PAID", [orderItem(1, 1), orderItem(3, 2)], { ...ADDRESS, deliveryRequest: "문 앞" }),
    order(2, "PENDING", [orderItem(2, 1)], { ...ADDRESS, deliveryRequest: null }),
    order(1, "CANCELED", [orderItem(4, 1)], null),
];

const CART = {
    userId: 1,
    totalCartPrice: PRODUCTS[0].price + PRODUCTS[2].price * 2,
    cartItemList: [
        { cartItemId: 1, productItemId: 1, quantity: 1, productName: PRODUCTS[0].name, productPrice: PRODUCTS[0].price },
        { cartItemId: 2, productItemId: 3, quantity: 2, productName: PRODUCTS[2].name, productPrice: PRODUCTS[2].price },
    ],
};

// 응답할 것이 없으면 undefined → 404. 화면이 새 API 를 부르기 시작하면 캡처 확인이 실패하니 여기에 추가한다
function find(path) {
    if (path === "/products") {
        return { content: PRODUCTS, page: 0, size: 20, totalElements: PRODUCTS.length, totalPages: 1, hasNext: false };
    }
    const product = path.match(/^\/products\/(\d+)$/);
    if (product) return PRODUCTS[Number(product[1]) - 1];
    const like = path.match(/^\/products\/(\d+)\/likes\/me$/);
    if (like) return { productId: Number(like[1]), liked: false, likeCount: 3 };
    if (path === "/carts/me") return CART;
    if (path === "/orders/me") return ORDERS;
    if (path === "/users/me/addresses") return [ADDRESS];
    return undefined;
}

createServer((request, response) => {
    const { pathname } = new URL(request.url, `http://localhost:${PORT}`);
    const headers = { "Content-Type": "application/json; charset=utf-8" };
    if (request.headers.origin === WEB_ORIGIN) {
        headers["Access-Control-Allow-Origin"] = WEB_ORIGIN;
        headers["Access-Control-Allow-Credentials"] = "true";
    }

    const data = pathname === "/health" ? "ok" : request.method === "GET" ? find(pathname.replace("/api/v1", "")) : undefined;
    const found = data !== undefined;
    response.writeHead(found ? 200 : 404, headers);
    response.end(JSON.stringify({ status: found ? "success" : "error", message: "mock", data: data ?? null }));
}).listen(PORT);
