# CreatorCrew AI

Android (Kotlin + Jetpack Compose) অ্যাপ — ৬ জন AI এজেন্ট (**Riya**, **Saif**, **Tania**, **Rahul**, **Soniya**, **Raju**) নিয়ে লাইভ ভিডিও প্রোডাকশন স্টুডিও। সম্পূর্ণ ফ্রি ও স্ট্যান্ডঅ্যালোন — নিজের এক বা একাধিক ফ্রি Gemini API Key অ্যাপের **Settings** থেকে বসিয়েই ব্যবহার করা যায়।

## GitHub থেকে APK বিল্ড ও ডাউনলোড করার নিয়ম

এই প্রজেক্টে **GitHub Actions** ওয়ার্কফ্লো (`.github/workflows/build-apk.yml`) আগে থেকেই সেটআপ করা আছে।

1. AI Studio-এর **GitHub** বাটন ব্যবহার করে প্রজেক্টটি আপনার GitHub রিপোজিটরিতে Push করুন।
2. Push শেষ হলে GitHub-এ আপনার রিপোজিটরির **Actions** ট্যাবে যান — **"Build & Download Android APK"** স্বয়ংক্রিয়ভাবে চালু হবে (চাইলে ম্যানুয়ালি **Run workflow** বাটনেও চালাতে পারবেন)।
3. বিল্ড সফল হলে নিচের যেকোনো একটি উপায়ে APK ডাউনলোড করুন:
   - **সরাসরি APK (সহজ উপায়):** রিপোজিটরির **Releases** ট্যাব থেকে **`CreatorCrew AI — Latest APK`** → **`CreatorCrew-AI-debug.apk`** ডাউনলোড করে ফোনে ইনস্টল করুন।
   - **Actions Artifact:** **Actions** → শেষ হওয়া রানটি খুলুন → **Artifacts** সেকশন থেকে **`CreatorCrew-AI-debug-apk`** ডাউনলোড করুন।

## Codemagic থেকে APK বিল্ড ও ডাউনলোড করার নিয়ম

এই প্রজেক্টে **Codemagic** কনফিগারেশন ফাইল (`codemagic.yaml`) যুক্ত করা আছে (প্রাইভেট GitHub রিপোতেও মাসে ৫০০ ফ্রি মিনিট)।

1. AI Studio থেকে প্রজেক্টটি আপনার GitHub রিপোজিটরিতে Push করুন।
2. [codemagic.io](https://codemagic.io)-তে GitHub অ্যাকাউন্ট দিয়ে লগইন করুন → **Add application** → **`Rafi`** রিপোজিটরি সিলেক্ট করুন।
3. **Configuration as code** অপশনে **`codemagic.yaml`** অটোমেটিক ডিটেক্ট হবে → **Start new build** (workflow: **`Build CreatorCrew AI APK (Android)`**) চাপুন।
4. বিল্ড শেষ হলে **Artifacts** সেকশন থেকে **`CreatorCrew-AI-debug.apk`** ডাউনলোড করে ফোনে ইনস্টল করুন।

