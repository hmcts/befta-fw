/**
 * 
 */
package uk.gov.hmcts.befta.dse.ccd;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * @author korneleehenry
 *
 */
class CcdRoleConfigTest {

    private static final String PUBLIC = "PUBLIC";
	private static final String CASEWORKER_ROLE = "caseworker-autotest1";

	/**
	 * Test method for {@link uk.gov.hmcts.befta.dse.ccd.CcdRoleConfig#CcdRoleConfig(java.lang.String, java.lang.String)}.
	 */
	@Test
	void testCcdRoleConfig() {
		CcdRoleConfig ccdRoleConfig = new CcdRoleConfig(CASEWORKER_ROLE, PUBLIC);
		assertThat(ccdRoleConfig.getRole()).isEqualTo(CASEWORKER_ROLE);
		assertThat(ccdRoleConfig.getSecurityClassification()).isEqualTo(PUBLIC);
	}
	/**
	 * Test method for {@link uk.gov.hmcts.befta.dse.ccd.CcdRoleConfig#CcdRoleConfig(java.lang.String, java.lang.String)}.
	 */
	@Test
	void testCcdRoleConfigEqual() {
		String role="caseworker-autotest2";
		String securityClassification="PUBLIC1";
		CcdRoleConfig ccdRoleConfig = new CcdRoleConfig(CASEWORKER_ROLE, PUBLIC);
		CcdRoleConfig ccdRoleConfigOther = new CcdRoleConfig(CASEWORKER_ROLE, PUBLIC);
		ccdRoleConfigOther.setRole(role);
		ccdRoleConfigOther.setSecurityClassification(securityClassification);
		CcdRoleConfig ccdRoleConfigSame = new CcdRoleConfig(CASEWORKER_ROLE, PUBLIC);
		assertThat(ccdRoleConfigSame).isNotNull();
		assertThat(ccdRoleConfigOther).isNotEqualTo(ccdRoleConfigSame);
		assertThat(ccdRoleConfig).isEqualTo(ccdRoleConfigSame);
		assertThat(ccdRoleConfig.hashCode()).isEqualTo(ccdRoleConfigSame.hashCode());
		assertThat(ccdRoleConfigOther.toString()).isNotNull();
	}

    @Test
    void shouldPreserveSnakeCaseJsonPropertyNames() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        CcdRoleConfig role = new CcdRoleConfig(CASEWORKER_ROLE, PUBLIC);

        var json = mapper.readTree(mapper.writeValueAsString(role));

        assertThat(json.path("role").asText()).isEqualTo(CASEWORKER_ROLE);
        assertThat(json.path("security_classification").asText()).isEqualTo(PUBLIC);
        assertThat(json.has("securityClassification")).isFalse();
        assertThat(mapper.readValue(json.toString(), CcdRoleConfig.class)).isEqualTo(role);
    }
}
