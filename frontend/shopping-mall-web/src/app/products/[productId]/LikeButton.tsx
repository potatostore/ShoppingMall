'use client';

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { CLIENT_API_URL, authFetch } from "@/lib/api";

type LikeStatus = {
    productId: number;
    liked: boolean;
    likeCount: number;
};

export default function LikeButton({ productId }: { productId: number }) {
    const router = useRouter();
    const likeUrl = `${CLIENT_API_URL}/products/${productId}/likes`;
    const [status, setStatus] = useState<LikeStatus | null>(null);
    const [loggedIn, setLoggedIn] = useState<boolean>(true);
    const [submitting, setSubmitting] = useState<boolean>(false);

    useEffect(() => {
        let cancelled = false;

        authFetch(`${likeUrl}/me`)
            .then(async (res) => {
                if (cancelled) return;
                if (res.status === 401) {
                    setLoggedIn(false);
                    return;
                }
                if (res.ok) {
                    const { data } = await res.json();
                    setStatus(data);
                }
            })
            .catch(() => {});

        return () => {
            cancelled = true;
        };
    }, [likeUrl]);

    const handleToggle = async () => {
        if (!loggedIn) {
            router.push("/login");
            return;
        }

        setSubmitting(true);
        try {
            const res = await authFetch(likeUrl, { method: status?.liked ? "DELETE" : "POST" });
            if (res.status === 401) {
                router.push("/login");
                return;
            }
            if (res.ok) {
                const { data } = await res.json();
                setStatus(data);
            }
        } finally {
            setSubmitting(false);
        }
    };

    const liked = status?.liked ?? false;

    return (
        <button
            type="button"
            onClick={handleToggle}
            disabled={submitting}
            aria-pressed={liked}
            className={`inline-flex h-10 cursor-pointer items-center gap-2 border px-4 text-xs font-medium transition-colors disabled:opacity-45 ${
 liked
 ? "border-ink bg-ink text-on-ink"
 : "border-line bg-background text-ink hover:border-line-strong"
 }`}
        >
            <span aria-hidden>{liked ? "♥" : "♡"}</span>
            <span>{liked ? "찜 취소" : "찜하기"}</span>
            {status && (
                <span className={`tabular-nums ${liked ? "text-on-ink/75" : "text-ink-muted"}`}>
                    {status.likeCount.toLocaleString("ko-KR")}
                </span>
            )}
        </button>
    );
}
