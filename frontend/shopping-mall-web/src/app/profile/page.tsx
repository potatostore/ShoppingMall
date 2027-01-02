import Link from "next/link";
import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { SERVER_API_URL, reissuePagePath } from "@/lib/api";
import ActionLink from "../components/ui/ActionLink";
import EmptyState from "../components/ui/EmptyState";
import PageShell from "../components/ui/PageShell";
import StatusBanner from "../components/ui/StatusBanner";
import ProfileEditor from "./ProfileEditor";

const userApiUrl = `${SERVER_API_URL}/users`;

type UserProfile = {
    userId: number;
    name: string;
    email: string;
    role: string;
    phoneNumber: string;
    birthday: string;
};

async function getMyProfile(): Promise<{ status: number; profile: UserProfile | null }> {
    const cookieStore = await cookies();

    try {
        const res = await fetch(`${userApiUrl}/me`, {
            cache: "no-store",
            headers: { Cookie: cookieStore.toString() },
        });

        if (!res.ok) {
            return { status: res.status, profile: null };
        }

        const { data } = await res.json();
        return { status: res.status, profile: data };
    } catch {
        return { status: 500, profile: null };
    }
}

export default async function ProfilePage({
    searchParams,
}: {
    searchParams: Promise<{ reissued?: string }>;
}) {
    const { reissued } = await searchParams;
    const { status, profile } = await getMyProfile();

    if (status === 401 && !reissued) {
        redirect(reissuePagePath("/profile"));
    }

    if (!profile) {
        return (
            <PageShell title="내 정보" size="md">
                {status === 401 ? (
                    <EmptyState
                        title="로그인이 필요합니다."
                        description="내 정보를 확인하려면 로그인해 주세요."
                        actionHref="/login"
                        actionLabel="로그인하러 가기"
                    />
                ) : (
                    <StatusBanner
                        tone="error"
                        action={
                            <ActionLink href="/profile" variant="secondary">
                                다시 시도
                            </ActionLink>
                        }
                    >
                        회원 정보를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.
                    </StatusBanner>
                )}
            </PageShell>
        );
    }

    return (
        <PageShell
            eyebrow="계정"
            title="내 정보"
            size="md"
            actions={
                <div className="flex items-center gap-4 text-xs text-ink-secondary">
                    <Link href="/likes" className="underline underline-offset-4 hover:text-ink">
                        찜한 상품
                    </Link>
                    <Link href="/orders" className="underline underline-offset-4 hover:text-ink">
                        주문 내역
                    </Link>
                </div>
            }
        >
            <ProfileEditor profile={profile} />
        </PageShell>
    );
}
