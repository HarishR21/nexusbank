<#import "template.ftl" as layout>
<@layout.registrationLayout; section>
  <#if section == "header">Check your email
  <#elseif section == "form">
    <form action="${url.loginAction}" method="post">
      <label for="code">Six-digit NexusBank code</label>
      <p>Valid for five minutes. Wait 30 seconds before requesting another.</p>
      <input id="code" name="code" inputmode="numeric" autocomplete="one-time-code" maxlength="6" autofocus />
      <button class="pf-v5-c-button pf-m-primary" type="submit">Verify</button>
      <button type="submit" name="resend" value="yes">Send another code</button>
      <#if !passwordReset>
      <button type="submit" name="enroll" value="yes">Verify and set up an authenticator app</button>
      </#if>
    </form>
  </#if>
</@layout.registrationLayout>
