package uk.gov.hmcts.befta.util;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

public class CucumberStepAnnotationUtilsTest {

    private static final String GIVEN = "GIVEN";
    private static final String THEN = "THEN";
    private static final String WHEN = "WHEN";

    private static final String SINGLE_TEST_ANNOTATION = "single test annotation";
    private static final List<String> SINGLE_TEST_ANNOTATION_RESULTS = Arrays.asList(
        "single test annotation", "single test annotation,", "single test annotation.");

    private static final String MULTIPLE_TEST_ANNOTATION_1 = "multiple test annotation 1";
    private static final List<String> MULTIPLE_TEST_ANNOTATION_1_RESULTS = Arrays.asList(
        "multiple test annotation 1", "multiple test annotation 1,", "multiple test annotation 1.");

    private static final String MULTIPLE_TEST_ANNOTATION_2 = "multiple test annotation 2";
    private static final List<String> MULTIPLE_TEST_ANNOTATION_2_RESULTS = Arrays.asList(
        "multiple test annotation 2", "multiple test annotation 2,", "multiple test annotation 2.");

    @Test
    public void injectCommonSyntacticFlexibilitiesIntoStepDefinitions_shouldAdjustSingleGivenCucumberStepAnnotation() { //NOSONAR
        // ARRANGE
        class SingleGiven {

            @Given(SINGLE_TEST_ANNOTATION)
            public SingleGiven singleGivenAnnotation() {
                return this;
            }

        }

        // ACT
        CucumberStepAnnotationUtils.injectCommonSyntacticFlexibilitiesIntoStepDefinitions(SingleGiven.class);

        // ASSERT
        Map<String, Map<String, List<String>>> annotationInfo = readAnnotations(SingleGiven.class);
        Assertions.assertTrue(annotationInfo.containsKey("singleGivenAnnotation"));

        Map<String, List<String>> methodAnnotationInfo = annotationInfo.get("singleGivenAnnotation");
        Assertions.assertTrue(methodAnnotationInfo.containsKey(GIVEN));
        Assertions.assertEquals(SINGLE_TEST_ANNOTATION_RESULTS, methodAnnotationInfo.get(GIVEN));

        // 100% test coverage: create class and call function
        (new SingleGiven()).singleGivenAnnotation();
    }

    @Test
    public void injectCommonSyntacticFlexibilitiesIntoStepDefinitions_shouldAdjustSingleThenCucumberStepAnnotation() { //NOSONAR
        // ARRANGE
        class SingleThen {

            @Then(SINGLE_TEST_ANNOTATION)
            public SingleThen singleThenAnnotation() {
                return this;
            }

        }

        // ACT
        CucumberStepAnnotationUtils.injectCommonSyntacticFlexibilitiesIntoStepDefinitions(SingleThen.class);

        // ASSERT
        Map<String, Map<String, List<String>>> annotationInfo = readAnnotations(SingleThen.class);
        Assertions.assertTrue(annotationInfo.containsKey("singleThenAnnotation"));

        Map<String, List<String>> methodAnnotationInfo = annotationInfo.get("singleThenAnnotation");
        Assertions.assertTrue(methodAnnotationInfo.containsKey(THEN));
        Assertions.assertEquals(SINGLE_TEST_ANNOTATION_RESULTS, methodAnnotationInfo.get(THEN));

        // 100% test coverage: create class and call function
        (new SingleThen()).singleThenAnnotation();
    }

    @Test
    public void injectCommonSyntacticFlexibilitiesIntoStepDefinitions_shouldAdjustSingleWhenCucumberStepAnnotation() { //NOSONAR
        // ARRANGE
        class SingleWhen {

            @When(SINGLE_TEST_ANNOTATION)
            public SingleWhen singleWhenAnnotation() {
                return this;
            }

        }

        // ACT
        CucumberStepAnnotationUtils.injectCommonSyntacticFlexibilitiesIntoStepDefinitions(SingleWhen.class);

        // ASSERT
        Map<String, Map<String, List<String>>> annotationInfo = readAnnotations(SingleWhen.class);
        Assertions.assertTrue(annotationInfo.containsKey("singleWhenAnnotation"));

        Map<String, List<String>> methodAnnotationInfo = annotationInfo.get("singleWhenAnnotation");
        Assertions.assertTrue(methodAnnotationInfo.containsKey(WHEN));
        Assertions.assertEquals(SINGLE_TEST_ANNOTATION_RESULTS, methodAnnotationInfo.get(WHEN));

        // 100% test coverage: create class and call function
        (new SingleWhen()).singleWhenAnnotation();
    }

    @Test
    public void injectCommonSyntacticFlexibilitiesIntoStepDefinitions_shouldAdjustSingleMixedCucumberStepAnnotations() { //NOSONAR
        // ARRANGE
        class SingleMixed {

            @Given(SINGLE_TEST_ANNOTATION)
            @When(SINGLE_TEST_ANNOTATION)
            public SingleMixed singleGivenWhenAnnotation() {
                return this;
            }

            @When(SINGLE_TEST_ANNOTATION)
            @Then(SINGLE_TEST_ANNOTATION)
            public SingleMixed singleWhenThenAnnotation() {
                return this;
            }

            @Given(SINGLE_TEST_ANNOTATION)
            @When(SINGLE_TEST_ANNOTATION)
            @Then(SINGLE_TEST_ANNOTATION)
            public SingleMixed singleAllAnnotation() {
                return this;
            }

        }

        // ACT
        CucumberStepAnnotationUtils.injectCommonSyntacticFlexibilitiesIntoStepDefinitions(SingleMixed.class);

        // ASSERT
        Map<String, Map<String, List<String>>> annotationInfo = readAnnotations(SingleMixed.class);
        Assertions.assertTrue(annotationInfo.containsKey("singleGivenWhenAnnotation"));
        Assertions.assertTrue(annotationInfo.containsKey("singleWhenThenAnnotation"));
        Assertions.assertTrue(annotationInfo.containsKey("singleAllAnnotation"));

        Map<String, List<String>> methodAnnotationInfo = annotationInfo.get("singleGivenWhenAnnotation");
        Assertions.assertTrue(methodAnnotationInfo.containsKey(GIVEN));
        Assertions.assertTrue(methodAnnotationInfo.containsKey(WHEN));
        Assertions.assertEquals(SINGLE_TEST_ANNOTATION_RESULTS, methodAnnotationInfo.get(GIVEN));
        Assertions.assertEquals(SINGLE_TEST_ANNOTATION_RESULTS, methodAnnotationInfo.get(WHEN));

        methodAnnotationInfo = annotationInfo.get("singleWhenThenAnnotation");
        Assertions.assertTrue(methodAnnotationInfo.containsKey(WHEN));
        Assertions.assertTrue(methodAnnotationInfo.containsKey(THEN));
        Assertions.assertEquals(SINGLE_TEST_ANNOTATION_RESULTS, methodAnnotationInfo.get(WHEN));
        Assertions.assertEquals(SINGLE_TEST_ANNOTATION_RESULTS, methodAnnotationInfo.get(THEN));

        methodAnnotationInfo = annotationInfo.get("singleAllAnnotation");
        Assertions.assertTrue(methodAnnotationInfo.containsKey(GIVEN));
        Assertions.assertTrue(methodAnnotationInfo.containsKey(WHEN));
        Assertions.assertTrue(methodAnnotationInfo.containsKey(THEN));
        Assertions.assertEquals(SINGLE_TEST_ANNOTATION_RESULTS, methodAnnotationInfo.get(GIVEN));
        Assertions.assertEquals(SINGLE_TEST_ANNOTATION_RESULTS, methodAnnotationInfo.get(WHEN));
        Assertions.assertEquals(SINGLE_TEST_ANNOTATION_RESULTS, methodAnnotationInfo.get(THEN));

        // 100% test coverage: create class and call function
        (new SingleMixed()).singleGivenWhenAnnotation().singleWhenThenAnnotation().singleAllAnnotation();
    }

    @Test
    public void injectCommonSyntacticFlexibilitiesIntoStepDefinitions_shouldAdjustMultipleGivenCucumberStepAnnotations() { //NOSONAR
        // ARRANGE
        class MultipleThen {

            @Given(MULTIPLE_TEST_ANNOTATION_1)
            @Given(MULTIPLE_TEST_ANNOTATION_2)
            public MultipleThen multipleGivenAnnotation() {
                return this;
            }

        }

        // ACT
        CucumberStepAnnotationUtils.injectCommonSyntacticFlexibilitiesIntoStepDefinitions(MultipleThen.class);

        // ASSERT
        Map<String, Map<String, List<String>>> annotationInfo = readAnnotations(MultipleThen.class);
        Assertions.assertTrue(annotationInfo.containsKey("multipleGivenAnnotation"));

        Map<String, List<String>> methodAnnotationInfo = annotationInfo.get("multipleGivenAnnotation");
        Assertions.assertTrue(methodAnnotationInfo.containsKey(GIVEN));
        Assertions.assertEquals(Arrays.asList(
            "multiple test annotation 1", "multiple test annotation 1,", "multiple test annotation 1.",
            "multiple test annotation 2", "multiple test annotation 2,", "multiple test annotation 2."),
            methodAnnotationInfo.get(GIVEN));

        // 100% test coverage: create class and call function
        (new MultipleThen()).multipleGivenAnnotation();
    }

    @Test
    public void injectCommonSyntacticFlexibilitiesIntoStepDefinitions_shouldAdjustMultipleThenCucumberStepAnnotations() { //NOSONAR
        // ARRANGE
        class MultipleThen {

            @Then(MULTIPLE_TEST_ANNOTATION_1)
            @Then(MULTIPLE_TEST_ANNOTATION_2)
            public MultipleThen multipleThenAnnotation() {
                return this;
            }

        }

        // ACT
        CucumberStepAnnotationUtils.injectCommonSyntacticFlexibilitiesIntoStepDefinitions(MultipleThen.class);

        // ASSERT
        Map<String, Map<String, List<String>>> annotationInfo = readAnnotations(MultipleThen.class);
        Assertions.assertTrue(annotationInfo.containsKey("multipleThenAnnotation"));

        Map<String, List<String>> methodAnnotationInfo = annotationInfo.get("multipleThenAnnotation");
        Assertions.assertTrue(methodAnnotationInfo.containsKey(THEN));
        Assertions.assertEquals(Arrays.asList(
            "multiple test annotation 1", "multiple test annotation 1,", "multiple test annotation 1.",
            "multiple test annotation 2", "multiple test annotation 2,", "multiple test annotation 2."),
            methodAnnotationInfo.get(THEN));

        // 100% test coverage: create class and call function
        (new MultipleThen()).multipleThenAnnotation();
    }

    @Test
    public void injectCommonSyntacticFlexibilitiesIntoStepDefinitions_shouldAdjustMultipleWhenCucumberStepAnnotations() { //NOSONAR
        // ARRANGE
        class MultipleThen {

            @When(MULTIPLE_TEST_ANNOTATION_1)
            @When(MULTIPLE_TEST_ANNOTATION_2)
            public MultipleThen multipleWhenAnnotation() {
                return this;
            }

        }

        // ACT
        CucumberStepAnnotationUtils.injectCommonSyntacticFlexibilitiesIntoStepDefinitions(MultipleThen.class);

        // ASSERT
        Map<String, Map<String, List<String>>> annotationInfo = readAnnotations(MultipleThen.class);
        Assertions.assertTrue(annotationInfo.containsKey("multipleWhenAnnotation"));

        Map<String, List<String>> methodAnnotationInfo = annotationInfo.get("multipleWhenAnnotation");
        Assertions.assertTrue(methodAnnotationInfo.containsKey(WHEN));
        Assertions.assertEquals(Arrays.asList(
            "multiple test annotation 1", "multiple test annotation 1,", "multiple test annotation 1.",
            "multiple test annotation 2", "multiple test annotation 2,", "multiple test annotation 2."),
            methodAnnotationInfo.get(WHEN));

        // 100% test coverage: create class and call function
        (new MultipleThen()).multipleWhenAnnotation();
    }

    @Test
    public void injectCommonSyntacticFlexibilitiesIntoStepDefinitions_shouldUseDeclaredMethodsLikeCucumber() { //NOSONAR
        class DeclaredMethodWithComma {

            @Given("a user with [{}],")
            public DeclaredMethodWithComma givenWithComma() {
                return this;
            }

        }

        CucumberStepAnnotationUtils.injectCommonSyntacticFlexibilitiesIntoStepDefinitions(
            DeclaredMethodWithComma.class);

        Map<String, Map<String, List<String>>> annotationInfo =
            readAnnotations(DeclaredMethodWithComma.class);
        Map<String, List<String>> methodAnnotationInfo = annotationInfo.get("givenWithComma");

        Assertions.assertEquals(Arrays.asList(
            "a user with [{}]", "a user with [{}],", "a user with [{}]."),
            methodAnnotationInfo.get(GIVEN));
    }

    @Test
    public void injectCommonSyntacticFlexibilitiesIntoStepDefinitions_shouldNotErrorWhenNoCucumberStepAnnotation() { //NOSONAR
        // ARRANGE
        class NoStepAnnotations {

            // NB: needs an annotation so re-use @Test as it is close at hand
            @Test
            public NoStepAnnotations notAStepAnnotation() {
                return this;
            }

            public NoStepAnnotations noAnnotations() {
                return this;
            }

        }

        // ACT
        CucumberStepAnnotationUtils.injectCommonSyntacticFlexibilitiesIntoStepDefinitions(NoStepAnnotations.class);

        // ASSERT
        Map<String, Map<String, List<String>>> annotationInfo = readAnnotations(NoStepAnnotations.class);
        Assertions.assertTrue(annotationInfo.containsKey("notAStepAnnotation"));
        Assertions.assertTrue(annotationInfo.containsKey("noAnnotations"));

        Map<String, List<String>> methodAnnotationInfo = annotationInfo.get("notAStepAnnotation");
        Assertions.assertTrue(methodAnnotationInfo.isEmpty());

        methodAnnotationInfo = annotationInfo.get("noAnnotations");
        Assertions.assertTrue(methodAnnotationInfo.isEmpty());

        // 100% test coverage: create class and call function
        (new NoStepAnnotations()).notAStepAnnotation().noAnnotations();
    }

    private Map<String, Map<String, List<String>>> readAnnotations(Class<?> testClass) {  //NOSONAR
        Map<String, Map<String, List<String>>> classAnnotationInfo = new HashMap<>();
        Method[] methods = testClass.getDeclaredMethods();

        for (Method m : methods) {
            Map<String, List<String>> methodAnnotationInfo = new HashMap<>();
            List<String> givenList = new ArrayList<>();
            List<String> thenList = new ArrayList<>();
            List<String> whenList = new ArrayList<>();
            Annotation[] annotations = m.getDeclaredAnnotations();

            for (Annotation a : annotations) {
                if (a instanceof Given) {
                    Assertions.assertEquals(Given.class, a.annotationType());
                    givenList.add(((Given)a).value());

                } else if (a instanceof Given.Givens) {
                    Assertions.assertEquals(Given.Givens.class, a.annotationType());
                    Given[] givens = ((Given.Givens)a).value();
                    for (Given g : givens) {
                        givenList.add((g).value());
                    }

                } else if (a instanceof Then) {
                    Assertions.assertEquals(Then.class, a.annotationType());
                    thenList.add(((Then)a).value());

                } else if (a instanceof Then.Thens) {
                    Assertions.assertEquals(Then.Thens.class, a.annotationType());
                    Then[] thens = ((Then.Thens)a).value();
                    for (Then t : thens) {
                        thenList.add((t).value());
                    }

                } else if (a instanceof When) {
                    Assertions.assertEquals(When.class, a.annotationType());
                    whenList.add(((When)a).value());

                } else if (a instanceof When.Whens) {
                    Assertions.assertEquals(When.Whens.class, a.annotationType());
                    When[] whens = ((When.Whens)a).value();
                    for (When g : whens) {
                        whenList.add((g).value());
                    }
                }
            }
            
            if (!givenList.isEmpty()) {
                methodAnnotationInfo.put(GIVEN, givenList);
            }

            if (!thenList.isEmpty()) {
                methodAnnotationInfo.put(THEN, thenList);
            }

            if (!whenList.isEmpty()) {
                methodAnnotationInfo.put(WHEN, whenList);
            }

            classAnnotationInfo.put(m.getName(), methodAnnotationInfo);
        }

        return classAnnotationInfo;
    }
}
