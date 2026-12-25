<#import "template.ftl" as layout>
<@layout.registrationLayout; section>
  <#if section == "header">Save your recovery codes
  <#elseif section == "form">
    <p>Keep these ten codes somewhere private. Each works once. Use them in order if you lose your authenticator.</p>
    <ol><#list codes as code><li><code>${code}</code></li></#list></ol>
    <form action="${url.loginAction}" method="post">
      <input type="hidden" name="generatedRecoveryAuthnCodes" value="${joined}" />
      <input type="hidden" name="generatedAt" value="${timestamp}" />
      <input type="hidden" name="userLabel" value="NexusBank recovery" />
      <label><input type="checkbox" name="confirm" required /> I saved the codes securely</label>
      <button class="pf-v5-c-button pf-m-primary" type="submit">Continue</button>
    </form>
  </#if>
</@layout.registrationLayout>
