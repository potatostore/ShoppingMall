import Link from "next/link";
import { COMPANY } from "../components/magazine/content";
import PageShell from "../components/ui/PageShell";

const HELP_LINKS = [
    { href: "/orders", label: "주문 내역 조회", desc: "결제 상태 확인 및 주문 취소 · 환불" },
    { href: "/find-id", label: "아이디 찾기", desc: "이름과 휴대폰 번호로 가입 이메일 조회" },
    { href: "/find-password", label: "비밀번호 찾기", desc: "비밀번호 재설정 안내" },
];

export default function SupportPage() {
    const contacts = COMPANY.contacts.filter((contact) => contact.label !== "회사명");

    return (
        <PageShell eyebrow="안내" title="고객센터" description="문의 사항이 있으시면 아래 연락처로 연락해 주세요." size="md">
            <section>
                <h2 className="mb-3 text-xs text-ink-muted">
                    연락처
                </h2>
                <dl className="divide-y divide-line border-y border-line text-sm">
                    {contacts.map((contact) => (
                        <div key={contact.label} className="flex items-center justify-between gap-6 py-4">
                            <dt className="text-ink-secondary">{contact.label}</dt>
                            <dd className="text-right text-xs text-ink">{contact.value}</dd>
                        </div>
                    ))}
                </dl>
            </section>

            <section className="mt-10">
                <h2 className="mb-3 text-xs text-ink-muted">
                    바로 가기
                </h2>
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
