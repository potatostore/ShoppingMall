'use client';

import React, { useState } from "react";
import { SITE } from "@/lib/site";
import { MESSAGES, logServerMessage } from "@/lib/messages";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { CLIENT_API_URL } from "@/lib/api";
import FormField from "../components/FormField";
import SocialLoginButtons from "../components/SocialLoginButtons";
import Button from "../components/ui/Button";
import PageShell from "../components/ui/PageShell";
import StatusBanner from "../components/ui/StatusBanner";

const userApiUrl = `${CLIENT_API_URL}/users`;

const SIGN_UP_TABS = [
    { state: "email", label: "이메일 가입" },
    { state: "social", label: "간편 가입" },
] as const;

export default function SignUpPage() {
    const router = useRouter();
    const [signUpState, setSignUpState] = useState<"email" | "social">("email");

    const [signUpName, setSignUpName] = useState<string>("");
    const [signUpEmail, setSignUpEmail] = useState<string>("");
    const [signUpPassword, setSignUpPassword] = useState<string>("");
    const [signUpPhoneNumber, setSignUpPhoneNumber] = useState<string>("");
    const [signUpBirthday, setSignUpBirthday] = useState<string>("");
    const [submitting, setSubmitting] = useState<boolean>(false);
    const [error, setError] = useState<string | null>(null);

    const handleSignUp = async (e: React.FormEvent<HTMLFormElement>) => {
        e.preventDefault();
        setSubmitting(true);
        setError(null);

        try {
            const response = await fetch(`${userApiUrl}/signup`, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({
                    signUpName,
                    signUpEmail,
                    signUpPassword,
                    signUpPhoneNumber,
                    signUpBirthday,
                }),
            });

            if (response.ok) {
                router.push("/login?registered=1");
                return;
            }

            const body = await response.json().catch(() => null);
            logServerMessage("signup", body);
            setError(
                "가입하지 못했습니다. 입력 형식을 확인하거나 이미 가입된 이메일인지 확인해 주세요."
            );
        } catch {
            setError(MESSAGES.network);
        } finally {
            setSubmitting(false);
        }
    };

    return (
        <PageShell eyebrow="계정" title="회원가입" description="가입 방법을 선택해 주세요." size="sm">
            <div role="tablist" className="mb-8 grid grid-cols-2 border-b border-line">
                {SIGN_UP_TABS.map((tab) => {
                    const active = signUpState === tab.state;
                    return (
                        <button
                            key={tab.state}
                            type="button"
                            role="tab"
                            aria-selected={active}
                            onClick={() => setSignUpState(tab.state)}
                            className={`-mb-px cursor-pointer border-b-2 py-3 text-sm transition-colors ${
 active
 ? "border-ink font-semibold text-ink"
 : "border-transparent text-ink-muted hover:text-ink"
 }`}
                        >
                            {tab.label}
                        </button>
                    );
                })}
            </div>

            {signUpState === "email" && (
                <form onSubmit={handleSignUp} className="flex flex-col gap-5">
                    <FormField
                        id="signUpEmail"
                        label="이메일"
                        type="email"
                        autoComplete="email"
                        placeholder="example@email.com"
                        required
                        value={signUpEmail}
                        onChange={(e) => setSignUpEmail(e.target.value)}
                    />
                    <FormField
                        id="signUpPassword"
                        label="비밀번호"
                        type="password"
                        autoComplete="new-password"
                        required
                        value={signUpPassword}
                        onChange={(e) => setSignUpPassword(e.target.value)}
                    />
                    <FormField
                        id="signUpName"
                        label="이름"
                        type="text"
                        autoComplete="name"
                        placeholder="홍길동"
                        hint="한글 3~5자로 입력해 주세요."
                        required
                        value={signUpName}
                        onChange={(e) => setSignUpName(e.target.value)}
                    />
                    <FormField
                        id="signUpPhoneNumber"
                        label="휴대폰 번호"
                        type="tel"
                        autoComplete="tel"
                        placeholder="01012345678"
                        hint="하이픈(-) 없이 010으로 시작하는 11자리 숫자"
                        required
                        value={signUpPhoneNumber}
                        onChange={(e) => setSignUpPhoneNumber(e.target.value)}
                    />
                    <FormField
                        id="signUpBirthday"
                        label="생년월일"
                        type="date"
                        required
                        value={signUpBirthday}
                        onChange={(e) => setSignUpBirthday(e.target.value)}
                    />

                    {error && <StatusBanner tone="error">{error}</StatusBanner>}

                    <Button type="submit" variant="primary" size="lg" fullWidth disabled={submitting} className="mt-1">
                        {submitting ? "가입 중..." : "가입하기"}
                    </Button>
                </form>
            )}

            {signUpState === "social" && (
                <div className="flex flex-col gap-5">
                    <p className="text-sm text-ink-secondary">
                        선택한 서비스의 로그인 화면에서 동의하면 {SITE.name} 계정이 자동으로 만들어집니다.
                    </p>
                    <SocialLoginButtons action="시작하기" />
                </div>
            )}

            <p className="mt-10 text-center text-xs text-ink-secondary">
                이미 계정이 있으신가요?{" "}
                <Link href="/login" className="font-semibold text-ink underline underline-offset-4">
                    로그인
                </Link>
            </p>
        </PageShell>
    );
}
