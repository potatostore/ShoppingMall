'use client';

import Link from "next/link";
import { MESSAGES, logServerMessage } from "@/lib/messages";
import React, { useState } from "react";
import { CLIENT_API_URL } from "@/lib/api";
import FormField from "../components/FormField";
import Button from "../components/ui/Button";
import EmptyState from "../components/ui/EmptyState";
import PageShell from "../components/ui/PageShell";
import StatusBanner from "../components/ui/StatusBanner";

const findPasswordApiUrl = `${CLIENT_API_URL}/users/find-password`;

export default function FindPasswordPage() {
    const [email, setEmail] = useState<string>("");
    const [name, setName] = useState<string>("");
    const [phoneNumber, setPhoneNumber] = useState<string>("");
    const [newPassword, setNewPassword] = useState<string>("");
    const [newPasswordCheck, setNewPasswordCheck] = useState<string>("");
    const [submitting, setSubmitting] = useState<boolean>(false);
    const [success, setSuccess] = useState<boolean>(false);
    const [error, setError] = useState<string | null>(null);

    const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
        e.preventDefault();
        if (newPassword !== newPasswordCheck) {
            setError("새 비밀번호가 서로 일치하지 않습니다.");
            return;
        }

        setSubmitting(true);
        setError(null);

        try {
            const response = await fetch(findPasswordApiUrl, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ email, name, phoneNumber, newPassword }),
            });

            if (response.status === 401 || response.status === 404) {
                setError("비밀번호 재설정 기능은 현재 준비 중입니다. 고객센터로 문의해 주세요.");
                return;
            }

            if (!response.ok) {
                const body = await response.json().catch(() => null);
                logServerMessage("find-password", body);
                setError("일치하는 회원 정보가 없습니다. 이메일·이름·휴대폰 번호를 다시 확인해 주세요.");
                return;
            }

            setSuccess(true);
        } catch {
            setError(MESSAGES.network);
        } finally {
            setSubmitting(false);
        }
    };

    if (success) {
        return (
            <PageShell eyebrow="계정" title="비밀번호 변경 완료" size="sm">
                <EmptyState
                    title="비밀번호가 변경되었습니다."
                    description="새 비밀번호로 다시 로그인해 주세요."
                    actionHref="/login"
                    actionLabel="로그인하러 가기"
                />
            </PageShell>
        );
    }

    return (
        <PageShell eyebrow="계정" title="비밀번호 찾기" description="가입 정보를 확인한 뒤 새 비밀번호를 설정합니다." size="sm">
            <form onSubmit={handleSubmit} className="flex flex-col gap-5">
                <FormField
                    id="find-pw-email"
                    label="이메일"
                    type="email"
                    placeholder="example@email.com"
                    required
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                />
                <FormField
                    id="find-pw-name"
                    label="이름"
                    type="text"
                    placeholder="홍길동"
                    required
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                />
                <FormField
                    id="find-pw-phone"
                    label="휴대폰 번호"
                    type="tel"
                    placeholder="01012345678"
                    required
                    value={phoneNumber}
                    onChange={(e) => setPhoneNumber(e.target.value)}
                />

                <div className="border-t border-line pt-2" />

                <FormField
                    id="find-pw-new"
                    label="새 비밀번호"
                    type="password"
                    autoComplete="new-password"
                    required
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                />
                <FormField
                    id="find-pw-new-check"
                    label="새 비밀번호 확인"
                    type="password"
                    autoComplete="new-password"
                    required
                    value={newPasswordCheck}
                    onChange={(e) => setNewPasswordCheck(e.target.value)}
                />

                {error && <StatusBanner tone="error">{error}</StatusBanner>}

                <Button type="submit" variant="primary" size="lg" fullWidth disabled={submitting}>
                    {submitting ? "처리 중..." : "비밀번호 변경"}
                </Button>
            </form>

            <div className="mt-8 text-center">
                <Link href="/login" className="inline-flex min-h-11 items-center px-1 text-sm text-ink-secondary underline underline-offset-4 hover:text-ink">
                    로그인으로 돌아가기
                </Link>
            </div>
        </PageShell>
    );
}
