import Link from "next/link";
import { COMPANY } from "../components/magazine/content";
import PageShell from "../components/ui/PageShell";
import { SERVER_API_URL } from "@/lib/api";
import {
    INQUIRY_PAGE_SIZE,
    INQUIRY_PATH,
    categoryLabel,
    formatInquiryDate,
    type InquiryPage,
} from "@/lib/inquiry";

const HELP_LINKS = [
    { href: "/orders", label: "주문 내역 조회", desc: "결제 상태 확인 및 주문 취소 · 환불" },
    { href: "/find-id", label: "아이디 찾기", desc: "이름과 휴대폰 번호로 가입 이메일 조회" },
    { href: "/find-password", label: "비밀번호 찾기", desc: "비밀번호 재설정 안내" },
];

// 목록은 공개 API라 서버에서 바로 조회한다. 실패하면 null을 돌려 화면에 안내만 띄운다
async function fetchInquiries(page: number): Promise<InquiryPage | null> {
    const params = new URLSearchParams({ page: String(page), size: String(INQUIRY_PAGE_SIZE) });
    try {
        const res = await fetch(`${SERVER_API_URL}${INQUIRY_PATH}?${params}`, { cache: "no-store" });
        if (!res.ok) {
            return null;
        }
        const { data } = await res.json();
        return data as InquiryPage;
    } catch {
        return null;
    }
}

function parsePage(value: string | undefined): number {
    const page = Number(value ?? 0);
    return Number.isInteger(page) && page >= 0 ? page : 0;
}

export default async function SupportPage({ searchParams }: { searchParams: Promise<{ page?: string }> }) {
    const page = parsePage((await searchParams).page);
    const inquiryPage = await fetchInquiries(page);
    const contacts = COMPANY.contacts.filter((contact) => contact.label !== "회사명");

    return (
        <PageShell
            eyebrow="안내"
            title="고객센터"
            description="문의 사항이 있으시면 문의 게시판에 남기거나 아래 연락처로 연락해 주세요."
            size="md"
            actions={
                <Link
                    href="/support/inquiries/new"
                    className="inline-flex h-11 items-center bg-ink px-5 text-sm font-medium text-on-ink transition-colors hover:bg-ink/85"
                >
                    문의하기
                </Link>
            }
        >
            <section aria-labelledby="inquiry-title">
                <h2 id="inquiry-title" className="text-lg font-semibold text-ink">
                    문의 게시판
                </h2>
                <p className="mt-1 text-sm text-ink-secondary">문의 내용과 답변은 작성자 본인만 볼 수 있습니다.</p>

                {inquiryPage === null ? (
                    <p className="mt-6 border-t border-line py-10 text-center text-sm text-ink-secondary">
                        문의 목록을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.
                    </p>
                ) : inquiryPage.content.length === 0 ? (
                    <p className="mt-6 border-t border-line py-10 text-center text-sm text-ink-secondary">
                        아직 등록된 문의가 없습니다.
                    </p>
                ) : (
                    <>
                        <div className="mt-6 hidden grid-cols-[4rem_6rem_1fr_6rem_6rem_6rem] gap-3 border-y border-ink py-3 text-center text-xs font-medium text-ink-secondary sm:grid">
                            <span>번호</span>
                            <span>분류</span>
                            <span>제목</span>
                            <span>작성자</span>
                            <span>작성일</span>
                            <span>상태</span>
                        </div>
                        <ul className="mt-6 border-t border-ink sm:mt-0 sm:border-t-0">
                            {inquiryPage.content.map((inquiry, index) => {
                                const number = inquiryPage.totalElements - (inquiryPage.page * inquiryPage.size + index);
                                return (
                                    <li key={inquiry.inquiryId} className="border-b border-line">
                                        <Link
                                            href={`/support/inquiries/${inquiry.inquiryId}`}
                                            className="grid grid-cols-[1fr_auto] gap-x-3 gap-y-1 py-4 text-sm transition-colors hover:bg-surface sm:grid-cols-[4rem_6rem_1fr_6rem_6rem_6rem] sm:items-center sm:py-3 sm:text-center"
                                        >
                                            <span className="hidden tabular-nums text-ink-muted sm:block">{number}</span>
                                            <span className="hidden text-ink-secondary sm:block">{categoryLabel(inquiry.category)}</span>
                                            <span className="min-w-0 truncate text-left text-ink">
                                                <span className="mr-2 text-xs text-ink-muted sm:hidden">{categoryLabel(inquiry.category)}</span>
                                                {inquiry.title}
                                            </span>
                                            <span className="hidden text-ink-secondary sm:block">{inquiry.writerName}</span>
                                            <span className="col-start-1 text-xs tabular-nums text-ink-muted sm:col-auto sm:text-sm">
                                                <span className="sm:hidden">{inquiry.writerName} · </span>
                                                {formatInquiryDate(inquiry.createdAt)}
                                            </span>
                                            <span
                                                className={`col-start-2 row-span-2 row-start-1 self-center text-xs font-medium sm:col-auto sm:row-auto ${
                                                    inquiry.answered ? "text-ink" : "text-ink-muted"
                                                }`}
                                            >
                                                {inquiry.answered ? "답변 완료" : "답변 대기"}
                                            </span>
                                        </Link>
                                    </li>
                                );
                            })}
                        </ul>

                        {inquiryPage.totalPages > 1 && (
                            <nav aria-label="문의 목록 쪽 이동" className="mt-8 flex items-center justify-center gap-2 text-sm">
                                {page > 0 ? (
                                    <Link href={`/support?page=${page - 1}`} className="inline-flex min-h-11 items-center px-3 text-ink hover:underline">
                                        이전
                                    </Link>
                                ) : (
                                    <span className="inline-flex min-h-11 items-center px-3 text-ink-muted/50">이전</span>
                                )}
                                <span className="tabular-nums text-ink-secondary">
                                    {page + 1} / {inquiryPage.totalPages}
                                </span>
                                {inquiryPage.hasNext ? (
                                    <Link href={`/support?page=${page + 1}`} className="inline-flex min-h-11 items-center px-3 text-ink hover:underline">
                                        다음
                                    </Link>
                                ) : (
                                    <span className="inline-flex min-h-11 items-center px-3 text-ink-muted/50">다음</span>
                                )}
                            </nav>
                        )}
                    </>
                )}
            </section>

            <section className="mt-12">
                <h2 className="mb-3 text-xs text-ink-muted">연락처</h2>
                <dl className="divide-y divide-line border-y border-line text-sm">
                    {contacts.map((contact) => (
                        <div key={contact.label} className="flex items-center justify-between gap-6 py-4">
                            <dt className="text-ink-secondary">{contact.label}</dt>
                            <dd className="text-right text-sm tabular-nums text-ink">{contact.value}</dd>
                        </div>
                    ))}
                </dl>
            </section>

            <section className="mt-10">
                <h2 className="mb-3 text-xs text-ink-muted">바로 가기</h2>
                <ul className="divide-y divide-line border-y border-line">
                    {HELP_LINKS.map((link) => (
                        <li key={link.href}>
                            <Link
                                href={link.href}
                                className="group flex items-center justify-between gap-4 py-4 transition-colors hover:bg-surface sm:px-2"
                            >
                                <div>
                                    <p className="text-sm font-medium text-ink group-hover:underline group-hover:underline-offset-4">
                                        {link.label}
                                    </p>
                                    <p className="mt-0.5 text-xs text-ink-secondary">{link.desc}</p>
                                </div>
                                <span className="text-xs text-ink-muted transition-transform group-hover:translate-x-0.5 group-hover:text-ink">
                                    →
                                </span>
                            </Link>
                        </li>
                    ))}
                </ul>
            </section>
        </PageShell>
    );
}
