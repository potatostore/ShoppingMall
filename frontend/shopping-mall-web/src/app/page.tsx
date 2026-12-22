import { cookies } from "next/headers";
import { SERVER_API_URL } from "@/lib/api";
import { LOOKS, type Look } from "./components/magazine/content";
import Magazine from "./components/magazine/Magazine";

type ApiProduct = {
    productId: number;
    name: string;
    price: number;
};

// 백엔드가 실행 중이면 실제 등록된 상품을 매거진 룩 항목에 순서대로 연결하고, 실패 시 기본 예시로 유지
async function getResolvedLooks(): Promise<Look[]> {
    try {
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), 1500);
        const res = await fetch(`${SERVER_API_URL}/products?size=16&sort=LATEST`, {
            cache: "no-store",
            signal: controller.signal,
        });
        clearTimeout(timer);

        if (!res.ok) return LOOKS;
        const body = await res.json();
        const products: ApiProduct[] = body?.data?.content ?? [];
        if (products.length === 0) return LOOKS;

        let cursor = 0;
        return LOOKS.map((look) => ({
            ...look,
            items: look.items.map((item) => {
                const matched = products[cursor];
                cursor += 1;
                if (!matched) return item;
                return {
                    ...item,
                    productId: matched.productId,
                    name: matched.name,
                    price: matched.price,
                };
            }),
        }));
    } catch {
        return LOOKS;
    }
}

export default async function Home() {
    const [cookieStore, looks] = await Promise.all([cookies(), getResolvedLooks()]);

    return <Magazine isLoggedIn={cookieStore.has("accessToken")} looks={looks} />;
}
