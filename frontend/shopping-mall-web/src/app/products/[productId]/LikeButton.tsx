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
            className="inline-flex h-11 min-w-11 cursor-pointer items-center justify-end gap-1.5 text-sm text-ink transition-opacity hover:opacity-70 disabled:cursor-not-allowed disabled:opacity-45"
        >
            <span className="underline underline-offset-4">{liked ? "찜 취소" : "찜하기"}</span>
            {status && status.likeCount > 0 && (
                <span className="text-[13px] tabular-nums text-ink-secondary">
                    {status.likeCount.toLocaleString("ko-KR")}
                </span>
            )}
        </button>
    );
}
