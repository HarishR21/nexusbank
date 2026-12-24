package tech.harishr.nexusbank.core.approval;

import java.util.HashMap;

import javax.sql.DataSource;

import org.flowable.engine.ProcessEngine;
import org.flowable.engine.delegate.JavaDelegate;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
@Profile("employee")
class WorkflowConfiguration {
	@Bean(destroyMethod="close")
	@DependsOnDatabaseInitialization
	ProcessEngine approvalEngine(DataSource source, PlatformTransactionManager transactions,
			ObjectProvider<WorkflowTasks> workflows) {
		var config = new SpringProcessEngineConfiguration();
		config.setDataSource(source);
		config.setTransactionManager(transactions);
		config.setDatabaseSchema("flowable");
		config.setDatabaseSchemaUpdate("false");
		config.setDisableIdmEngine(true);
		config.setDisableEventRegistry(true);
		JavaDelegate sweep = execution -> workflows.getObject().catchUp();
		var delegates = new HashMap<Object,Object>();
		delegates.put("deadlineSweep",sweep);
		config.setBeans(delegates);
		config.setAsyncExecutorCorePoolSize(1);
		config.setAsyncExecutorMaxPoolSize(1);
		config.setAsyncExecutorActivate(true);
		var engine = config.buildProcessEngine();
		engine.getRepositoryService().createDeployment().name("Staff approvals").enableDuplicateFiltering()
				.addClasspathResource("review.bpmn20.xml").addClasspathResource("transfer.bpmn20.xml").deploy();
		engine.getRepositoryService().createDeployment().name("Approval deadlines").enableDuplicateFiltering()
				.addClasspathResource("deadlines.bpmn20.xml").deploy();
		config.start();
		return engine;
	}
}
