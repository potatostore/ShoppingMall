import PageShell from "./components/ui/PageShell";
import EmptyState from "./components/ui/EmptyState";

export default function NotFound() {
    return (
        <PageShell title="페이지를 찾을 수 없습니다" size="md">
            <EmptyState
                title="요청하신 페이지가 없거나 주소가 바뀌었습니다."
                description="주소를 다시 확인하시거나 매거진으로 돌아가 주세요."
                actionHref="/"
                actionLabel="매거진으로 돌아가기"
                secondaryHref="/products"
                secondaryLabel="전체 상품 보기"
            />
        </PageShell>
    );
}
