<template>
  <div class="login-shell">
    <header class="login-header">
      <div class="brand"><span class="brand-mark" aria-hidden="true">P</span><span>PORIA</span></div>
    </header>
    <main class="login-main">
      <section class="login-card" aria-labelledby="login-title">
        <h2 id="login-title">{{ title }}</h2>
        <p class="login-intro">{{ intro }}</p>
        <slot />
      </section>
    </main>
    <footer class="login-footer">
      <span class="footer-tagline">LESS, BUT BETTER.</span>
      <small class="login-copyright">© 2026 Poria Platform</small>
    </footer>
  </div>
</template>

<script setup>
defineProps({
  title: { type: String, required: true },
  intro: { type: String, required: true }
})
</script>

<style scoped>
.login-shell {
  --el-color-primary: #202020;
  --el-color-primary-light-3: #626262;
  --el-color-primary-light-5: #949494;
  --el-color-primary-light-7: #c6c6c6;
  --el-color-primary-light-9: #f2f2f2;
  --el-color-primary-dark-2: #080808;
  --el-input-text-color: #242424;
  --login-input-fill: #fafafa;
  display: grid;
  grid-template-rows: auto 1fr auto;
  min-height: 100vh;
  min-height: 100dvh;
  padding: 38px 52px 24px;
  background: #fff;
  color: #242424;
}
.login-header { padding-bottom: 28px; border-bottom: 1px solid #eee; }
.brand { display: flex; align-items: center; gap: 12px; font-size: 24px; line-height: 32px; font-weight: 700; }
.brand-mark { display: grid; width: 30px; height: 30px; place-items: center; border-radius: 6px; background: #202020; color: #fff; font-size: 22px; font-weight: 700; }
.login-main { display: flex; align-items: center; justify-content: center; min-width: 0; padding: 48px 0; }
.login-card { width: min(390px, 100%); }
h2 { margin: 0 0 12px; color: #242424; font-size: 32px; line-height: 44px; letter-spacing: -.025em; }
.login-intro { margin: 0 0 34px; color: #858585; font-size: 14px; line-height: 22px; }
.login-card :deep(.submit-button) { width: 100%; height: 48px; border-radius: 3px; font-size: 15px; font-weight: 600; letter-spacing: .12em; }
.login-footer { position: relative; display: flex; justify-content: center; min-height: 18px; color: #aaa; font-size: 12px; line-height: 18px; }
.footer-tagline { position: absolute; left: 0; font-size: 10px; letter-spacing: .02em; }
.login-copyright { font-size: 12px; }
@media (max-width: 600px) {
  .login-shell { padding: 24px 20px 20px; }
  .login-header { padding-bottom: 22px; }
  .brand { font-size: 22px; }
  .login-main { padding: 38px 0; }
  h2 { font-size: 28px; }
  .footer-tagline { display: none; }
}
</style>
