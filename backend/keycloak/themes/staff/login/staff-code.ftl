<#import "template.ftl" as layout>
<@layout.registrationLayout; section>
  <#if section == "header">Staff verification
  <#elseif section == "form">
    <form action="${url.loginAction}" method="post">
      <label for="code">Six-digit authenticator code</label>
      <input id="code" name="code" inputmode="numeric" autocomplete="one-time-code" maxlength="6" required autofocus />
      <button class="pf-v5-c-button pf-m-primary" type="submit">Sign in</button>
      <p>Lost your device? Contact your manager for verified recovery.</p>
    </form>
  </#if>
</@layout.registrationLayout>
