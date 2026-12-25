<#import "template.ftl" as layout>
<@layout.registrationLayout; section>
  <#if section == "header">Verify your authenticator
  <#elseif section == "form">
    <form action="${url.loginAction}" method="post">
      <#if hasDevice>
      <label for="code">Six-digit authenticator code</label>
      <input id="code" name="code" inputmode="numeric" autocomplete="one-time-code" maxlength="6" autofocus />
      <button class="pf-v5-c-button pf-m-primary" type="submit">Verify</button>
      <#if !passwordReset>
      <button name="change" value="regenerate">Verify and replace all recovery codes</button>
      <p>Changing to email removes the app and all recovery codes.</p>
      <button name="change" value="email">Verify and switch to email</button>
      </#if>
      </#if>
      <#if passwordReset>
      <p>If you lost your device, complete authenticator recovery before resetting your password.</p>
      <#else>
      <#if hasCodes>
      <button name="change" value="recover">Replace lost app using a recovery code</button>
      </#if>
      <details>
        <summary>Need help from a branch?</summary>
        <p>Show this reference in person during identity verification. Keep this tab open.</p>
        <code>${branchReference}</code>
        <button name="change" value="branch">Use branch approval and replace lost app</button>
      </details>
      </#if>
    </form>
  </#if>
</@layout.registrationLayout>
