'use client';

import React, { Suspense, useState } from "react";
import { SITE } from "@/lib/site";
import { MESSAGES } from "@/lib/messages";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { CLIENT_API_URL, safeNextPath } from "@/lib/api";
import FormField from "../components/FormField";
import SocialLoginButtons from "../components/SocialLoginButtons";
import Button from "../components/ui/Button";
import PageShell from "../components/ui/PageShell";
import StatusBanner from "../components/ui/StatusBanner";

const userApiUrl = `${CLIENT_API_URL}/users`;

function SignInContent() {
    const router = useRouter();
    const searchParams = useSearchParams();
    const registered = searchParams.get("registered") === "1";
    const nextPath = safeNextPath(searchParams.get("next"));

    const [email, setEmail] = useState<string>("");
    const [logInPassword, setLogInPassword] = useState<string>("");
    const [submitting, setSubmitting] = useState<boolean>(false);
    const [error, setError] = useState<string | null>(null);

    const handleLogIn = async (e: React.FormEvent<HTMLFormElement>) => {
        e.preventDefault();
        setSubmitting(true);
        setError(null);

        try {
            const response = await fetch(`${userApiUrl}/login`, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                credentials: "include",
                body: JSON.stringify({ email, logInPassword }),
            });

            if (response.ok) {
                router.push(nextPath);
                router.refresh();
            } else {
                setError("이메일 또는 비밀번호가 올바르지 않습니다.");
            }
        } catch {
            setError(MESSAGES.network);
        } finally {
            setSubmitting(false);
        }
    };

    return (
        <PageShell eyebrow="계정" title="로그인" description={`${SITE.name} 계정으로 로그인합니다.`} size="sm">
            {registered && (
                <div className="mb-6">
                    <StatusBanner tone="success">회원가입이 완료되었습니다. 로그인해 주세요.</StatusBanner>
                </div>
            )}

            <form onSubmit={handleLogIn} className="flex flex-col gap-5">
                <FormField
                    id="email"
                    label="이메일"
                    type="email"
                    autoComplete="email"
                    placeholder="example@email.com"
                    required
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                />
                <FormField
                    id="password"
                    label="비밀번호"
                    type="password"
                    autoComplete="current-password"
                    required
                    value={logInPassword}
                    onChange={(e) => setLogInPassword(e.target.value)}
                />

                {error && <StatusBanner tone="error">{error}</StatusBanner>}

                <Button type="submit" variant="primary" size="lg" fullWidth disabled={submitting} className="mt-1">
                    {submitting ? "로그인 중..." : "로그인"}
                </Button>
            </form>

            <div className="mt-4 flex items-center justify-center gap-2 text-sm text-ink-secondary">
                <Link href="/find-id" className="inline-flex min-h-11 items-center px-1 hover:text-ink">아이디 찾기</Link>
                <span className="h-3 w-px bg-line" />
                <Link href="/find-password" className="inline-flex min-h-11 items-center px-1 hover:text-ink">비밀번호 찾기</Link>
                <span className="h-3 w-px bg-line" />
                <Link href="/signup" className="inline-flex min-h-11 items-center px-1 font-semibold text-ink underline underline-offset-4">회원가입</Link>
            </div>

            <div className="my-8 flex items-center gap-4 text-xs text-ink-muted">
                <span className="h-px flex-1 bg-line" />
                간편 로그인
                <span className="h-px flex-1 bg-line" />
            </div>

            <SocialLoginButtons />
        </PageShell>
    );
}

export default function SignInPage() {
    return (
        <Suspense
            fallback={
                <PageShell eyebrow="계정" title="로그인" size="sm">
                    <div className="h-64 animate-pulse border border-line bg-surface" />
                </PageShell>
            }
        >
            <SignInContent />
        </Suspense>
    );
}
