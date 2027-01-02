import { cookies } from "next/headers";
import LoginForm from "./LoginForm";

export default async function SignInPage() {
    const cookieStore = await cookies();
    return <LoginForm isLoggedIn={cookieStore.has("accessToken")} />;
}
