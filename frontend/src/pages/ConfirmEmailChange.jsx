import { useEffect, useRef, useState } from "react";
import { CheckCircle2, AlertCircle, Loader2 } from "lucide-react";
import { confirmEmailChange } from "../api";

export default function ConfirmEmailChange() {
  const [status, setStatus] = useState("loading"); // loading | success | error
  const [message, setMessage] = useState("");
  const startedRef = useRef(false);

  useEffect(() => {
    if (startedRef.current) return;
    startedRef.current = true;

    const params = new URLSearchParams(window.location.search);
    const token = params.get("token");

    if (!token) {
      setStatus("error");
      setMessage("Missing confirmation token. Please check the link from your email.");
      return;
    }

    confirmEmailChange(token)
      .then((res) => {
        localStorage.removeItem("companyos_token");
        localStorage.removeItem("companyos_current_user");
        setStatus("success");
        setMessage(res?.message || "Your email address has been updated. Please sign in with your new email.");
      })
      .catch((err) => {
        setStatus("error");
        setMessage(err?.message || "Could not confirm email change. The link may be invalid or expired.");
      });
  }, []);

  return (
    <div className="min-h-screen bg-gray-50 flex items-center justify-center p-4">
      <div className="bg-white rounded-xl border border-gray-200 max-w-md w-full p-8 shadow-sm text-center space-y-4">
        <div className="text-xl font-bold text-blue-600">◆ CompanyOS</div>

        {status === "loading" && (
          <>
            <Loader2 className="animate-spin text-blue-600 mx-auto" size={36} />
            <h1 className="text-lg font-bold text-gray-900">Confirming your new email…</h1>
            <p className="text-sm text-gray-500">Please wait a moment.</p>
          </>
        )}

        {status === "success" && (
          <>
            <CheckCircle2 className="text-green-600 mx-auto" size={40} />
            <h1 className="text-lg font-bold text-gray-900">Email Address Updated</h1>
            <p className="text-sm text-gray-600">{message}</p>
            <a
              href="/"
              className="inline-block mt-2 bg-blue-600 hover:bg-blue-700 text-white px-6 py-2.5 rounded-lg text-sm font-semibold transition-colors"
            >
              Go to Login
            </a>
          </>
        )}

        {status === "error" && (
          <>
            <AlertCircle className="text-red-600 mx-auto" size={40} />
            <h1 className="text-lg font-bold text-gray-900">Confirmation Failed</h1>
            <p className="text-sm text-red-700">{message}</p>
            <a
              href="/"
              className="inline-block mt-2 bg-gray-100 hover:bg-gray-200 text-gray-800 px-6 py-2.5 rounded-lg text-sm font-semibold transition-colors"
            >
              Back to Login
            </a>
          </>
        )}
      </div>
    </div>
  );
}
