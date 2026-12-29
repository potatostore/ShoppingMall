'use client';

import React, { Suspense, useState } from "react";
import Image from "next/image";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { MESSAGES } from "@/lib/messages";
import { CLIENT_API_URL, safeNextPath } from "@/lib/api";
import FormField from "../components/FormField";
import MobileNav from "../components/MobileNav";
import SocialLoginButtons from "../components/SocialLoginButtons";
import Button from "../components/ui/Button";
import StatusBanner from "../components/ui/StatusBanner";

const userApiUrl = `${CLIENT_API_URL}/users`;

// 상단 화보 컷 + 하단 그라데이션 위 큰 제목 (규칙집 6장 8번 상단 사진형). 사진은 칸 끝까지 여백 0
function LoginHero({ isLoggedIn }: { isLoggedIn: boolean }) {
    return (
        <div className="relative h-[260px] overflow-hidden bg-ink">
            <Image
                src="/magazine/look-3.jpg"
                alt="짙은 작업 재킷을 입은 모델"
                fill
                priority
                sizes="(min-width: 448px) 448px, 100vw"
                className="origin-top scale-[2.2] object-cover object-[50%_0%]"
            />
            <Link
                href="/"
                className="absolute left-3 top-2 z-10 inline-flex h-12 min-w-11 items-center px-2 text-sm text-on-ink underline-offset-4 hover:underline"
            >
                뒤로
            </Link>
            <div className="absolute right-2 top-2 z-10">
                <MobileNav isLoggedIn={isLoggedIn} light />
            </div>
            <div aria-hidden="true" className="absolute inset-x-0 bottom-0 h-20 bg-gradient-to-b from-ink/0 to-ink/85" />
            <h1 className="absolute bottom-1 left-5 font-display text-5xl font-normal leading-[1.35] text-on-ink">
                로그인
            </h1>
        </div>
    );
}

function SignInContent({ isLoggedIn }: { isLoggedIn: boolean }) {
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
                setError("이메일 또는 비밀번호가 올바르지 않습니다. 다시 확인해 주세요.");
            }
        } catch {
            setError(MESSAGES.network);
        } finally {
            setSubmitting(false);
        }
    };

    return (
        <main className="mx-auto w-full max-w-md pb-16">
            <LoginHero isLoggedIn={isLoggedIn} />

            <div className="px-5 pt-5">
                {registered && (
                    <div className="mb-5">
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
                        error={error ?? undefined}
                    />

                    <Button type="submit" variant="primary" size="lg" fullWidth disabled={submitting} className="mt-2">
                        {submitting ? "로그인 중..." : "로그인"}
                    </Button>
                </form>

                <nav aria-label="계정 찾기와 가입" className="mt-2 flex items-center justify-between text-sm text-ink">
                    <Link href="/find-id" className="inline-flex min-h-11 items-center underline-offset-4 hover:underline">
                        아이디 찾기
                    </Link>
                    <Link href="/find-password" className="inline-flex min-h-11 items-center underline-offset-4 hover:underline">
                        비밀번호 찾기
                    </Link>
                    <Link href="/signup" className="inline-flex min-h-11 items-center font-bold underline underline-offset-4">
                        회원가입
                    </Link>
                </nav>

                <p className="mt-6 text-xs leading-[18px] text-ink-secondary">간편 로그인</p>
                <div className="mt-2">
                    <SocialLoginButtons />
                </div>
            </div>
        </main>
    );
}

export default function LoginForm({ isLoggedIn }: { isLoggedIn: boolean }) {
    return (
        <Suspense
            fallback={
                <main className="mx-auto w-full max-w-md pb-16">
                    <div role="status" aria-label="불러오는 중">
                        <div className="h-[260px] animate-pulse bg-surface" />
                        <div className="mx-5 mt-5 h-64 animate-pulse bg-surface" />
                    </div>
                </main>
            }
        >
            <SignInContent isLoggedIn={isLoggedIn} />
        </Suspense>
    );
}
