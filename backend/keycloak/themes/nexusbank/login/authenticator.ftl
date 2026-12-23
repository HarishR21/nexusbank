<#import "template.ftl" as layout>
<@layout.registrationLayout; section>
  <#if section == "header">Verify your authenticator
  <#elseif section == "form">
    <form action="${url.loginAction}" method="post">
      <label for="code">Six-digit authenticator code</label>
      <input id="code" name="code" inputmode="numeric" autocomplete="one-time-code" maxlength="6" autofocus />
      <button class="pf-v5-c-button pf-m-primary" type="submit">Verify</button>
      <p>Changing to email removes the app and all recovery codes.</p>
      <button name="change" value="email">Verify and switch to email</button>
    </form>
  </#if>
</@layout.registrationLayout>
