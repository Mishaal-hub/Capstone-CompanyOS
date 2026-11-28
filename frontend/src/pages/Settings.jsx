import { useState, useEffect } from "react";
import { User, Bell, Shield, Mail, Loader2, Check, X } from "lucide-react";
import {
  getProfile,
  updateProfile,
  changePassword,
  updateNotificationPrefs,
  requestEmailChange,
} from "../api";

const PREF_ITEMS = [
  { key: "taskReminders", label: "Task reminders" },
  { key: "projectUpdates", label: "Project updates" },
  { key: "mateInsights", label: "Mate insights" },
  { key: "weeklyDigest", label: "Weekly digest" },
];

export default function Settings() {
  const [profile, setProfile] = useState(null);
  const [loading, setLoading] = useState(true);

  // Profile form state
  const [fullName, setFullName] = useState("");
  const [savingProfile, setSavingProfile] = useState(false);
  const [profileError, setProfileError] = useState("");
  const [profileSuccess, setProfileSuccess] = useState("");

  // Email change form state
  const [newEmail, setNewEmail] = useState("");
  const [emailCurrentPw, setEmailCurrentPw] = useState("");
  const [savingEmail, setSavingEmail] = useState(false);
  const [emailError, setEmailError] = useState("");
  const [emailSuccess, setEmailSuccess] = useState("");

  // Password change dialog state
  const [pwDialogOpen, setPwDialogOpen] = useState(false);
  const [currentPw, setCurrentPw] = useState("");
  const [newPw, setNewPw] = useState("");
  const [confirmPw, setConfirmPw] = useState("");
  const [savingPw, setSavingPw] = useState(false);
  const [pwError, setPwError] = useState("");
  const [pwSuccess, setPwSuccess] = useState("");

  // Notification preferences state
  const [prefs, setPrefs] = useState({
    taskReminders: true,
    projectUpdates: true,
    mateInsights: true,
    weeklyDigest: true,
  });
  const [savingPrefs, setSavingPrefs] = useState(false);
  const [prefsError, setPrefsError] = useState("");
  const [prefsSuccess, setPrefsSuccess] = useState("");

  useEffect(() => {
    loadProfile();
  }, []);

  async function loadProfile() {
    setLoading(true);
    setProfileError("");
    try {
      const data = await getProfile();
      setProfile(data);
      setFullName(data.fullName || "");
      if (data.notificationPreferences) {
        setPrefs({
          taskReminders: data.notificationPreferences.taskReminders ?? true,
          projectUpdates: data.notificationPreferences.projectUpdates ?? true,
          mateInsights: data.notificationPreferences.mateInsights ?? true,
          weeklyDigest: data.notificationPreferences.weeklyDigest ?? true,
        });
      }
    } catch (err) {
      setProfileError("Could not load profile: " + err.message);
    } finally {
      setLoading(false);
    }
  }

  async function handleSaveProfile(e) {
    e.preventDefault();
    setProfileError("");
    setProfileSuccess("");
    if (!fullName.trim()) {
      setProfileError("Name cannot be empty.");
      return;
    }
    setSavingProfile(true);
    try {
      const updated = await updateProfile({ fullName: fullName.trim() });
      setProfile(updated);
      setFullName(updated.fullName || "");
      setProfileSuccess("Profile updated successfully.");
    } catch (err) {
      setProfileError(err.message);
    } finally {
      setSavingProfile(false);
    }
  }

  async function handleRequestEmailChange(e) {
    e.preventDefault();
    setEmailError("");
    setEmailSuccess("");
    if (!newEmail.trim()) {
      setEmailError("Enter a new email address.");
      return;
    }
    if (!emailCurrentPw) {
      setEmailError("Enter your current password.");
      return;
    }
    setSavingEmail(true);
    try {
      const res = await requestEmailChange({
        newEmail: newEmail.trim(),
        currentPassword: emailCurrentPw,
      });
      setEmailSuccess(res?.message || "Confirmation link sent to your new email address.");
      setNewEmail("");
      setEmailCurrentPw("");
      await loadProfile();
    } catch (err) {
      setEmailError(err.message);
    } finally {
      setSavingEmail(false);
    }
  }

  async function handleChangePassword(e) {
    e.preventDefault();
    setPwError("");
    setPwSuccess("");
    if (!currentPw) {
      setPwError("Enter your current password.");
      return;
    }
    if (!newPw) {
      setPwError("Enter a new password.");
      return;
    }
    if (newPw.length < 8) {
      setPwError("New password must be at least 8 characters.");
      return;
    }
    if (newPw !== confirmPw) {
      setPwError("New passwords do not match.");
      return;
    }
    if (newPw === currentPw) {
      setPwError("New password must differ from current password.");
      return;
    }
    setSavingPw(true);
    try {
      await changePassword({ currentPassword: currentPw, newPassword: newPw });
      setPwSuccess("Password changed successfully.");
      setCurrentPw("");
      setNewPw("");
      setConfirmPw("");
      setPwDialogOpen(false);
    } catch (err) {
      setPwError(err.message);
    } finally {
      setSavingPw(false);
    }
  }

  async function handleTogglePref(key) {
    const next = { ...prefs, [key]: !prefs[key] };
    setPrefs(next);
    setPrefsError("");
    setPrefsSuccess("");
    setSavingPrefs(true);
    try {
      const saved = await updateNotificationPrefs(next);
      setPrefs({
        taskReminders: saved.taskReminders ?? next.taskReminders,
        projectUpdates: saved.projectUpdates ?? next.projectUpdates,
        mateInsights: saved.mateInsights ?? next.mateInsights,
        weeklyDigest: saved.weeklyDigest ?? next.weeklyDigest,
      });
      setPrefsSuccess("Notification preferences saved.");
    } catch (err) {
      setPrefs(prefs);
      setPrefsError(err.message);
    } finally {
      setSavingPrefs(false);
    }
  }

  if (loading) {
    return (
      <div className="flex items-center justify-center h-64">
        <Loader2 className="animate-spin text-blue-600" size={32} />
      </div>
    );
  }

  const isGoogleAccount = profile?.authProvider?.includes("GOOGLE");

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-gray-900">Settings</h1>
        <p className="text-sm text-gray-500">Manage your account and preferences.</p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div className="lg:col-span-2 space-y-6">
          {/* Profile section */}
          <div className="bg-white rounded-xl border border-gray-200 p-6">
            <div className="flex items-center gap-2 mb-4">
              <User size={18} className="text-blue-600" />
              <h2 className="font-bold text-gray-900">Profile</h2>
            </div>

            {profileError && (
              <div className="mb-4 bg-red-50 border border-red-200 rounded-lg p-3 text-sm text-red-700">
                {profileError}
              </div>
            )}
            {profileSuccess && (
              <div className="mb-4 bg-green-50 border border-green-200 rounded-lg p-3 text-sm text-green-700 flex items-center gap-2">
                <Check size={14} /> {profileSuccess}
              </div>
            )}

            <form onSubmit={handleSaveProfile} className="space-y-4">
              <div>
                <label className="text-sm font-medium text-gray-700 mb-1 block">Full name</label>
                <input
                  className="w-full px-4 py-2.5 border border-gray-200 rounded-lg text-sm outline-none focus:ring-2 focus:ring-blue-500"
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  maxLength={100}
                  placeholder="Your full name"
                />
              </div>
              <div>
                <label className="text-sm font-medium text-gray-700 mb-1 block">Current email address</label>
                <input
                  className="w-full px-4 py-2.5 border border-gray-200 rounded-lg text-sm bg-gray-50 text-gray-500 cursor-not-allowed"
                  value={profile?.email || ""}
                  readOnly
                />
              </div>
              <button
                type="submit"
                disabled={savingProfile}
                className="bg-blue-600 hover:bg-blue-700 disabled:bg-blue-400 text-white px-6 py-2.5 rounded-lg text-sm font-semibold flex items-center gap-2 transition-colors"
              >
                {savingProfile ? <><Loader2 size={14} className="animate-spin" /> Saving…</> : "Save Changes"}
              </button>
            </form>
          </div>

          {/* Email change section */}
          <div className="bg-white rounded-xl border border-gray-200 p-6">
            <div className="flex items-center gap-2 mb-4">
              <Mail size={18} className="text-blue-600" />
              <h2 className="font-bold text-gray-900">Change Email Address</h2>
            </div>

            {profile?.pendingEmail && (
              <div className="mb-4 bg-amber-50 border border-amber-200 rounded-lg p-3 text-sm text-amber-800">
                Pending change to <span className="font-semibold">{profile.pendingEmail}</span>. Check your inbox to confirm.
              </div>
            )}

            {isGoogleAccount ? (
              <div className="bg-gray-50 border border-gray-200 rounded-lg p-4 text-sm text-gray-500">
                Email changes are disabled because your account is linked to Google sign-in.
              </div>
            ) : (
              <>
                {emailError && (
                  <div className="mb-4 bg-red-50 border border-red-200 rounded-lg p-3 text-sm text-red-700">
                    {emailError}
                  </div>
                )}
                {emailSuccess && (
                  <div className="mb-4 bg-green-50 border border-green-200 rounded-lg p-3 text-sm text-green-700 flex items-center gap-2">
                    <Check size={14} /> {emailSuccess}
                  </div>
                )}
                <form onSubmit={handleRequestEmailChange} className="space-y-4">
                  <div>
                    <label className="text-sm font-medium text-gray-700 mb-1 block">New email address</label>
                    <input
                      type="email"
                      className="w-full px-4 py-2.5 border border-gray-200 rounded-lg text-sm outline-none focus:ring-2 focus:ring-blue-500"
                      value={newEmail}
                      onChange={(e) => setNewEmail(e.target.value)}
                      placeholder="new@company.com"
                    />
                  </div>
                  <div>
                    <label className="text-sm font-medium text-gray-700 mb-1 block">Current password</label>
                    <input
                      type="password"
                      className="w-full px-4 py-2.5 border border-gray-200 rounded-lg text-sm outline-none focus:ring-2 focus:ring-blue-500"
                      value={emailCurrentPw}
                      onChange={(e) => setEmailCurrentPw(e.target.value)}
                      autoComplete="current-password"
                      placeholder="Confirm with your current password"
                    />
                  </div>
                  <button
                    type="submit"
                    disabled={savingEmail}
                    className="bg-blue-600 hover:bg-blue-700 disabled:bg-blue-400 text-white px-6 py-2.5 rounded-lg text-sm font-semibold flex items-center gap-2 transition-colors"
                  >
                    {savingEmail ? <><Loader2 size={14} className="animate-spin" /> Sending…</> : "Send Confirmation Link"}
                  </button>
                </form>
              </>
            )}
          </div>

          {/* Password change section */}
          <div className="bg-white rounded-xl border border-gray-200 p-6">
            <div className="flex items-center justify-between mb-4">
              <div className="flex items-center gap-2">
                <Shield size={18} className="text-blue-600" />
                <h2 className="font-bold text-gray-900">Password</h2>
              </div>
              {!isGoogleAccount && (
                <button
                  type="button"
                  onClick={() => {
                    setPwError("");
                    setPwDialogOpen(true);
                  }}
                  className="bg-blue-600 hover:bg-blue-700 text-white px-4 py-2 rounded-lg text-sm font-semibold transition-colors"
                >
                  Change Password
                </button>
              )}
            </div>

            {pwSuccess && (
              <div className="mb-4 bg-green-50 border border-green-200 rounded-lg p-3 text-sm text-green-700 flex items-center gap-2">
                <Check size={14} /> {pwSuccess}
              </div>
            )}

            {isGoogleAccount ? (
              <div className="bg-gray-50 border border-gray-200 rounded-lg p-4 text-sm text-gray-500">
                Password management is disabled because your account uses Google sign-in.
              </div>
            ) : (
              <p className="text-sm text-gray-500">
                Update your password regularly to keep your account secure.
              </p>
            )}
          </div>

          {/* Notifications preferences */}
          <div className="bg-white rounded-xl border border-gray-200 p-6">
            <div className="flex items-center justify-between mb-4">
              <div className="flex items-center gap-2">
                <Bell size={18} className="text-blue-600" />
                <h2 className="font-bold text-gray-900">Notification Preferences</h2>
              </div>
              {savingPrefs && <Loader2 size={16} className="animate-spin text-blue-600" />}
            </div>

            {prefsError && (
              <div className="mb-4 bg-red-50 border border-red-200 rounded-lg p-3 text-sm text-red-700">
                {prefsError}
              </div>
            )}
            {prefsSuccess && (
              <div className="mb-4 bg-green-50 border border-green-200 rounded-lg p-3 text-sm text-green-700 flex items-center gap-2">
                <Check size={14} /> {prefsSuccess}
              </div>
            )}

            <div className="space-y-3">
              {PREF_ITEMS.map(({ key, label }) => (
                <label key={key} className="flex items-center justify-between p-3 rounded-lg bg-gray-50 cursor-pointer">
                  <span className="text-sm text-gray-700">{label}</span>
                  <input
                    type="checkbox"
                    checked={Boolean(prefs[key])}
                    onChange={() => handleTogglePref(key)}
                    disabled={savingPrefs}
                    className="w-4 h-4 rounded border-gray-300 text-blue-600 focus:ring-blue-500"
                  />
                </label>
              ))}
            </div>
          </div>
        </div>

        {/* Security sidebar */}
        <div className="space-y-4">
          <div className="bg-white rounded-xl border border-gray-200 p-6">
            <div className="flex items-center gap-2 mb-4">
              <Shield size={18} className="text-blue-600" />
              <h2 className="font-bold text-gray-900">Security</h2>
            </div>
            <div className="space-y-3 text-sm">
              <div className="flex items-center gap-2 text-green-600">
                <span className="w-2 h-2 rounded-full bg-green-500" /> Email verified
              </div>
              <div className="flex items-center gap-2 text-gray-600">
                <span className="w-2 h-2 rounded-full bg-blue-500" /> Session active
              </div>
              {isGoogleAccount && (
                <div className="flex items-center gap-2 text-gray-600">
                  <span className="w-2 h-2 rounded-full bg-orange-400" /> Google linked
                </div>
              )}
            </div>
          </div>

          <div className="bg-white rounded-xl border border-gray-200 p-6">
            <h3 className="font-bold text-gray-900 text-sm mb-3">Account Info</h3>
            <div className="space-y-2 text-sm text-gray-600">
              <div><span className="font-medium">Role:</span> {profile?.role || "—"}</div>
              <div><span className="font-medium">Sign-in:</span> {
                profile?.authProvider === "GOOGLE" ? "Google" :
                profile?.authProvider === "LOCAL,GOOGLE" ? "Email + Google" : "Email"
              }</div>
            </div>
          </div>
        </div>
      </div>

      {/* Change Password Dialog */}
      {pwDialogOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4">
          <div className="bg-white rounded-xl border border-gray-200 max-w-md w-full p-6 shadow-xl">
            <div className="flex items-center justify-between mb-4">
              <h3 className="font-bold text-gray-900 text-lg">Change Password</h3>
              <button
                type="button"
                onClick={() => setPwDialogOpen(false)}
                className="text-gray-400 hover:text-gray-600"
                aria-label="Close"
              >
                <X size={18} />
              </button>
            </div>

            {pwError && (
              <div className="mb-4 bg-red-50 border border-red-200 rounded-lg p-3 text-sm text-red-700">
                {pwError}
              </div>
            )}

            <form onSubmit={handleChangePassword} className="space-y-4">
              <div>
                <label className="text-sm font-medium text-gray-700 mb-1 block">Current password</label>
                <input
                  type="password"
                  className="w-full px-4 py-2.5 border border-gray-200 rounded-lg text-sm outline-none focus:ring-2 focus:ring-blue-500"
                  value={currentPw}
                  onChange={(e) => setCurrentPw(e.target.value)}
                  autoComplete="current-password"
                  placeholder="Enter current password"
                />
              </div>
              <div>
                <label className="text-sm font-medium text-gray-700 mb-1 block">New password</label>
                <input
                  type="password"
                  className="w-full px-4 py-2.5 border border-gray-200 rounded-lg text-sm outline-none focus:ring-2 focus:ring-blue-500"
                  value={newPw}
                  onChange={(e) => setNewPw(e.target.value)}
                  autoComplete="new-password"
                  placeholder="At least 8 characters"
                />
              </div>
              <div>
                <label className="text-sm font-medium text-gray-700 mb-1 block">Confirm new password</label>
                <input
                  type="password"
                  className="w-full px-4 py-2.5 border border-gray-200 rounded-lg text-sm outline-none focus:ring-2 focus:ring-blue-500"
                  value={confirmPw}
                  onChange={(e) => setConfirmPw(e.target.value)}
                  autoComplete="new-password"
                  placeholder="Repeat new password"
                />
                {confirmPw && newPw !== confirmPw && (
                  <p className="text-xs text-red-500 mt-1">Passwords do not match.</p>
                )}
              </div>
              <div className="flex justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={() => setPwDialogOpen(false)}
                  className="px-4 py-2 rounded-lg text-sm font-medium text-gray-600 hover:bg-gray-100"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={savingPw}
                  className="bg-blue-600 hover:bg-blue-700 disabled:bg-blue-400 text-white px-5 py-2 rounded-lg text-sm font-semibold flex items-center gap-2 transition-colors"
                >
                  {savingPw ? <><Loader2 size={14} className="animate-spin" /> Updating…</> : "Update Password"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
