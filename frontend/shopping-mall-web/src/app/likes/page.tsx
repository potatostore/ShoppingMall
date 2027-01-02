'use client';

import Link from "next/link";
import { useEffect, useState } from "react";
import { CLIENT_API_URL, authFetch } from "@/lib/api";
import { formatKstDate } from "@/lib/date";
import Button from "../components/ui/Button";
import EmptyState from "../components/ui/EmptyState";
import PageShell from "../components/ui/PageShell";
import Skeleton from "../components/ui/Skeleton";
import StatusBanner from "../components/ui/StatusBanner";

const myLikesUrl = `${CLIENT_API_URL}/users/me/likes`;

type LikedProduct = {
    productId: number;
    name: string;
    price: number;
    stock: number;
    likedAt?: string | null;
};

export default function LikesPage() {
    const [likes, setLikes] = useState<LikedProduct[] | "unauthorized" | "error" | null>(null);

    useEffect(() => {
        let cancelled = false;

        authFetch(myLikesUrl)
            .then(async (res) => {
                if (cancelled) return;
                if (res.status === 401) {
                    setLikes("unauthorized");
                    return;
                }
                if (!res.ok) {
                    setLikes("error");
                    return;
                }
                const { data } = await res.json();
                setLikes(data ?? []);
            })
            .catch(() => {
                if (!cancelled) setLikes("error");
            });

        return () => {
            cancelled = true;
        };
    }, []);

    const handleUnlike = async (productId: number) => {
        const res = await authFetch(`${CLIENT_API_URL}/products/${productId}/likes`, { method: "DELETE" });
        if (res.ok) {
            setLikes((prev) => (Array.isArray(prev) ? prev.filter((item) => item.productId !== productId) : prev));
        }
    };

    return (
        <PageShell
            eyebrow="쇼핑"
            title="찜한 상품"
            size="md"
            actions={
                <Link href="/profile" className="inline-flex min-h-11 items-center px-1 text-sm text-ink-secondary underline underline-offset-4 hover:text-ink">
                    내 정보
                </Link>
            }
        >
            {likes === null && (
                <Skeleton className="space-y-3">
                    {Array.from({ length: 3 }).map((_, idx) => (
                        <div key={idx} className="h-20 bg-surface" />
                    ))}
                </Skeleton>
            )}

            {likes === "unauthorized" && (
                <EmptyState
                    title="로그인이 필요합니다."
                    description="찜한 상품 목록을 보려면 로그인해 주세요."
                    actionHref="/login"
                    actionLabel="로그인하러 가기"
                />
            )}

            {likes === "error" && (
                <StatusBanner
                    tone="error"
                    action={
                        <Button variant="secondary" size="md" onClick={() => window.location.reload()}>
                            다시 시도
                        </Button>
                    }
                >
                    찜한 상품을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.
                </StatusBanner>
            )}

            {Array.isArray(likes) && likes.length === 0 && (
                <EmptyState
                    title="찜한 상품이 없습니다."
                    description="마음에 드는 상품에서 찜하기를 눌러 저장해 보세요."
                    actionHref="/products"
                    actionLabel="전체 상품 보기"
                />
            )}

            {Array.isArray(likes) && likes.length > 0 && (
                <ul className="divide-y divide-line border-y border-line">
                    {likes.map((item) => (
                        <li key={item.productId} className="flex items-center justify-between gap-4 py-4">
                            <Link href={`/products/${item.productId}`} className="group flex min-w-0 items-center gap-4">
                                <div className="flex h-16 w-14 shrink-0 items-center justify-center border border-line bg-surface text-lg text-ink-muted">
                                    {item.name.slice(0, 1)}
                                </div>
                                <div className="min-w-0">
                                    <p className="truncate text-sm font-medium text-ink group-hover:underline group-hover:underline-offset-4">
                                        {item.name}
                                    </p>
                                    <p className="mt-1 text-xs tabular-nums text-ink-secondary">
                                        {item.price.toLocaleString("ko-KR")}원 · {item.stock > 0 ? `재고 ${item.stock}개` : "품절"}
                                    </p>
                                    {formatKstDate(item.likedAt) && (
                                        <p className="mt-0.5 text-xs tabular-nums text-ink-muted">
                                            {formatKstDate(item.likedAt)} 찜
                                        </p>
                                    )}
                                </div>
                            </Link>
                            <Button variant="secondary" size="sm" onClick={() => handleUnlike(item.productId)}>
                                찜 취소
                            </Button>
                        </li>
                    ))}
                </ul>
            )}
        </PageShell>
    );
}
