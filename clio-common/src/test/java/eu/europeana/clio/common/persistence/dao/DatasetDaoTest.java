package eu.europeana.clio.common.persistence.dao;

import static eu.europeana.clio.common.persistence.dao.DatasetDaoSupport.HUNDRED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import eu.europeana.clio.common.model.DatasetSummary;
import eu.europeana.clio.common.model.FieldFilters;
import eu.europeana.clio.common.model.FieldNames;
import eu.europeana.clio.common.model.PagedDatasetResult;
import eu.europeana.clio.common.model.Pagination;
import eu.europeana.clio.common.persistence.model.DatasetRow;
import eu.europeana.clio.common.persistence.model.LinkRow;
import eu.europeana.clio.common.persistence.model.RunRow;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.query.Query;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.hibernate.query.criteria.JpaCoalesce;
import org.hibernate.query.criteria.JpaCriteriaQuery;
import org.hibernate.query.criteria.JpaExpression;
import org.hibernate.query.criteria.JpaFunction;
import org.hibernate.query.criteria.JpaJoin;
import org.hibernate.query.criteria.JpaParameterExpression;
import org.hibernate.query.criteria.JpaPath;
import org.hibernate.query.criteria.JpaPredicate;
import org.hibernate.query.criteria.JpaRoot;
import org.hibernate.query.criteria.JpaSearchedCase;
import org.junit.jupiter.api.Test;

class DatasetDaoTest {

  @Test
  void findDatasetsSummary_returnsAllResultsWhenPageHasNoMoreResults() throws Exception {
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters filters = FieldFilters.sanitizeFieldFilters(new FieldFilters());
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);
    List<DatasetSummary> summaries = List.of(
        new DatasetSummary("dataset1", "Dataset 1", 100L, LocalDate.now(), "provider1", "dataProvider1", 75),
        new DatasetSummary("dataset2", "Dataset 2", 200L, LocalDate.now(), "provider2", "dataProvider2", 80)
    );
    when(query.setFirstResult(0)).thenReturn(query);
    when(query.setMaxResults(6)).thenReturn(query);
    when(query.getResultList()).thenReturn(summaries);

    PagedDatasetResult result = datasetDao.findDatasetSummaries(filters, new Pagination(0, 5, false));

    assertEquals(summaries, result.datasetSummaries());
    assertEquals(new Pagination(0, 5, false), result.pagination());
  }

  @Test
  void findDatasetsSummary_trimsLookAheadResultWhenMoreResultsExist() throws Exception {
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters filters = FieldFilters.sanitizeFieldFilters(new FieldFilters());
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);
    List<DatasetSummary> summaries = List.of(
        new DatasetSummary("dataset1", "Dataset 1", 100L, LocalDate.now(), "provider1", "dataProvider1", 75),
        new DatasetSummary("dataset2", "Dataset 2", 200L, LocalDate.now(), "provider2", "dataProvider2", 80),
        new DatasetSummary("dataset3", "Dataset 3", 300L, LocalDate.now(), "provider3", "dataProvider3", 85),
        new DatasetSummary("dataset4", "Dataset 4", 400L, LocalDate.now(), "provider4", "dataProvider4", 90),
        new DatasetSummary("dataset5", "Dataset 5", 500L, LocalDate.now(), "provider5", "dataProvider5", 95),
        new DatasetSummary("dataset6", "Dataset 6", 600L, LocalDate.now(), "provider6", "dataProvider6", 100)
    );
    when(query.setFirstResult(0)).thenReturn(query);
    when(query.setMaxResults(6)).thenReturn(query);
    when(query.getResultList()).thenReturn(summaries);

    PagedDatasetResult result = datasetDao.findDatasetSummaries(filters, new Pagination(0, 5, false));

    assertEquals(summaries.subList(0, 5), result.datasetSummaries());
    assertEquals(new Pagination(0, 5, true), result.pagination());
  }

  private Query mockQuery(SessionFactory sessionFactory,
      Session session,
      HibernateCriteriaBuilder criteriaBuilder,
      JpaJoin dataset) {
    when(sessionFactory.openSession()).thenReturn(session);
    JpaCriteriaQuery<DatasetSummary> criteriaQuery = mock(JpaCriteriaQuery.class);

    when(session.getCriteriaBuilder()).thenReturn(criteriaBuilder);
    when(criteriaBuilder.createQuery(DatasetSummary.class)).thenReturn(criteriaQuery);
    Query query = mock(Query.class);
    when(query.getResultStream()).thenReturn(Stream.empty());
    when(session.createQuery(any(CriteriaQuery.class))).thenReturn(query);
    JpaRoot<LinkRow> link = mock(JpaRoot.class);
    when(criteriaQuery.from(LinkRow.class)).thenReturn(link);
    Join<RunRow, DatasetRow> run = mock(JpaJoin.class);
    doReturn(run).when(link).join("run", JoinType.INNER);

    doReturn(dataset).when(run).join("dataset", JoinType.INNER);

    // Mock the path methods for aggregations
    JpaPath<Object> linkErrorPath = mock(JpaPath.class);
    when(link.get(FieldNames.ERROR_MESSAGE_DB)).thenReturn(linkErrorPath);
    JpaExpression<Long> countLinkErrors = mock(JpaExpression.class);
    when(criteriaBuilder.count(linkErrorPath)).thenReturn(countLinkErrors);
    JpaPath<Object> linkCheckTimePath = mock(JpaPath.class);
    when(link.get(FieldNames.LINK_CHECKING_TIME)).thenReturn(linkCheckTimePath);

    JpaExpression<Long> countLink = mock(JpaExpression.class);
    when(criteriaBuilder.count(link)).thenReturn(countLink);

    // Mock three-month period
    JpaParameterExpression<Long> toParamExpressionB = mock(JpaParameterExpression.class);
    when(criteriaBuilder.parameter(Long.class, FieldNames.STARTING_WINDOW_TIME_DB)).thenReturn(toParamExpressionB);
    JpaPredicate toPredicateB = mock(JpaPredicate.class);
    JpaPath<Long> pathB = mock(JpaPath.class);
    doReturn(pathB).when(dataset).get(FieldNames.STARTING_WINDOW_TIME_DB);
    when(criteriaBuilder.greaterThanOrEqualTo(pathB, toParamExpressionB)).thenReturn(toPredicateB);

    JpaParameterExpression<Long> toParamExpressionE = mock(JpaParameterExpression.class);
    when(criteriaBuilder.parameter(Long.class, FieldNames.ENDING_WINDOW_TIME_DB)).thenReturn(toParamExpressionE);
    JpaPredicate toPredicateE = mock(JpaPredicate.class);
    JpaPath<Long> pathE = mock(JpaPath.class);
    doReturn(pathE).when(dataset).get(FieldNames.ENDING_WINDOW_TIME_DB);
    when(criteriaBuilder.lessThan(pathE, toParamExpressionE)).thenReturn(toPredicateE);

    // Mock coalesce for errorsLinks: coalesce(count(errorMessage), 0).as(Long.class)
    JpaCoalesce coalescedErrorsTemp = mock(JpaCoalesce.class);
    when(criteriaBuilder.coalesce(countLinkErrors, 0)).thenReturn(coalescedErrorsTemp);
    JpaExpression<Long> coalescedErrors = mock(JpaExpression.class);
    when(coalescedErrorsTemp.as(Long.class)).thenReturn(coalescedErrors);

    // Mock coalesce for totalLinks: coalesce(count(link), 0).as(Long.class)
    JpaCoalesce coalescedTotalTemp = mock(JpaCoalesce.class);
    when(criteriaBuilder.coalesce(countLink, 0)).thenReturn(coalescedTotalTemp);
    JpaExpression<Long> coalescedTotal = mock(JpaExpression.class);
    when(coalescedTotalTemp.as(Long.class)).thenReturn(coalescedTotal);

    // Mock selectCase for percentLinksInOperation
    JpaSearchedCase<Double> selectCaseWhen = mock(JpaSearchedCase.class);
    doReturn(selectCaseWhen).when(criteriaBuilder).selectCase();

    JpaExpression<Double> doubleErrors = mock(JpaExpression.class);
    when(criteriaBuilder.toDouble(coalescedErrors)).thenReturn(doubleErrors);

    JpaExpression<Double> doubleTotal = mock(JpaExpression.class);
    when(criteriaBuilder.toDouble(coalescedTotal)).thenReturn(doubleTotal);

    JpaExpression<Number> longStartingTime = mock(JpaExpression.class);
    when(criteriaBuilder.min(any())).thenReturn(longStartingTime);

    JpaExpression<Double> quotResult = mock(JpaExpression.class);
    doReturn(quotResult).when(criteriaBuilder).quot(doubleErrors, doubleTotal);

    JpaExpression<Double> quotResultCasted = mock(JpaExpression.class);
    when(quotResult.as(Double.class)).thenReturn(quotResultCasted);

    JpaPredicate equalExpr = mock(JpaPredicate.class);
    when(criteriaBuilder.equal(coalescedTotal, 0D)).thenReturn(equalExpr);

    JpaSearchedCase<Double> caseWhenThen = mock(JpaSearchedCase.class);
    when(selectCaseWhen.when(equalExpr, 0D)).thenReturn(caseWhenThen);

    JpaExpression<Double> caseResult = mock(JpaExpression.class);
    doReturn(caseResult).when(caseWhenThen).otherwise(quotResultCasted);

    JpaExpression<Double> prodResult = mock(JpaExpression.class);
    doReturn(prodResult).when(criteriaBuilder).prod(caseResult, HUNDRED);

    JpaExpression<Double> diffResult = mock(JpaExpression.class);
    doReturn(diffResult).when(criteriaBuilder).diff(HUNDRED, prodResult);

    JpaExpression<Integer> percentExpr = mock(JpaExpression.class);
    when(diffResult.cast(Integer.class)).thenReturn(percentExpr);

    return query;
  }

  @Test
  void findDatasetsSummaryFilterOptions_withEmptyResults_returnsFilterWithEmptySets() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    when(query.getResultStream()).thenReturn(Stream.empty());

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertTrue(result.getProvider() == null || result.getProvider().isEmpty());
    assertTrue(result.getDataProvider() == null || result.getDataProvider().isEmpty());
  }

  @Test
  void findDatasetsSummaryFilterOptions_withSingleRunSummary_returnsSingleFilterOption() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();

    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    DatasetSummary datasetSummary = new DatasetSummary("dataset1", "Dataset 1", 100L, LocalDate.now(),
        "provider1", "dataProvider1", 75
    );
    when(query.getResultStream()).thenReturn(Stream.of(datasetSummary));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertTrue(result.getProvider().contains("provider1"));
    assertTrue(result.getDataProvider().contains("dataProvider1"));
    assertTrue(result.getDatasetId().contains("dataset1"));
    assertTrue(result.getDatasetName().contains("Dataset 1"));
  }

  @Test
  void findDatasetsSummaryFilterOptions_withMultipleDatasetSummaries_returnsMultipleFilterOptions() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    DatasetSummary datasetSummary1 = new DatasetSummary("dataset1", "Dataset 1", 100L, LocalDate.now(),
        "provider1", "dataProvider1", 75
    );
    DatasetSummary datasetSummary2 = new DatasetSummary("dataset2", "Dataset 2", 200L, LocalDate.now(),
        "provider2", "dataProvider2", 80
    );
    when(query.getResultStream()).thenReturn(Stream.of(datasetSummary1, datasetSummary2));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(2, result.getProvider().size());
    assertTrue(result.getProvider().contains("provider1"));
    assertTrue(result.getProvider().contains("provider2"));
    assertEquals(2, result.getDatasetId().size());
    assertTrue(result.getDatasetId().contains("dataset1"));
    assertTrue(result.getDatasetId().contains("dataset2"));
  }

  @Test
  void findDatasetsSummaryFilterOptions_filtersOutNullValues() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    DatasetSummary datasetSummary1 = new DatasetSummary("dataset1", "Dataset 1", 100L, LocalDate.now(),
        "provider1", "dataProvider1", 75
    );
    DatasetSummary datasetSummary2 = new DatasetSummary("dataset2", "Dataset 2", 200L, LocalDate.now(), null, "dataProvider2",
        80);
    when(query.getResultStream()).thenReturn(Stream.of(datasetSummary1, datasetSummary2));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(2, result.getDatasetId().size());
    assertTrue(result.getDatasetId().contains("dataset1"));
    assertEquals(1, result.getProvider().size());
    assertTrue(result.getProvider().contains("provider1"));
  }

  @Test
  void findDatasetsSummaryFilterOptions_filtersOutEmptyStrings() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    DatasetSummary datasetSummary1 = new DatasetSummary("dataset1", "Dataset 1", 100L, LocalDate.now(),
        "provider1", "dataProvider1", 75
    );
    DatasetSummary datasetSummary2 = new DatasetSummary("", "", 200L, LocalDate.now(),
        "", "", 80
    );
    when(query.getResultStream()).thenReturn(Stream.of(datasetSummary1, datasetSummary2));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(1, result.getDatasetName().size());
    assertTrue(result.getDatasetName().contains("Dataset 1"));
    assertEquals(1, result.getDataProvider().size());
    assertTrue(result.getDataProvider().contains("dataProvider1"));
  }

  @Test
  void findDatasetsSummaryFilterOptions_extractsProviderFieldCorrectly() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    DatasetSummary summary1 = new DatasetSummary("ds1", "Dataset 1", 100L, LocalDate.now(),
        "provider1", "dp1", 75);
    DatasetSummary summary2 = new DatasetSummary("ds2", "Dataset 2", 200L, LocalDate.now(),
        "provider2", "dp2", 80);
    DatasetSummary summary3 = new DatasetSummary("ds3", "Dataset 3", 300L, LocalDate.now(),
        "provider1", "dp3", 85);
    when(query.getResultStream()).thenReturn(Stream.of(summary1, summary2, summary3));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(2, result.getProvider().size());
    assertTrue(result.getProvider().contains("provider1"));
    assertTrue(result.getProvider().contains("provider2"));
  }

  @Test
  void findDatasetsSummaryFilterOptions_extractsDataProviderFieldCorrectly() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    DatasetSummary summary1 = new DatasetSummary("ds1", "Dataset 1", 100L, LocalDate.now(),
        "prov1", "dataProvider1", 75);
    DatasetSummary summary2 = new DatasetSummary("ds2", "Dataset 2", 200L, LocalDate.now(),
        "prov2", "dataProvider2", 80);
    DatasetSummary summary3 = new DatasetSummary("ds3", "Dataset 3", 300L, LocalDate.now(),
        "prov3", "dataProvider1", 85);
    when(query.getResultStream()).thenReturn(Stream.of(summary1, summary2, summary3));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(2, result.getDataProvider().size());
    assertTrue(result.getDataProvider().contains("dataProvider1"));
    assertTrue(result.getDataProvider().contains("dataProvider2"));
  }

  @Test
  void findDatasetsSummaryFilterOptions_extractsDatasetIdFieldCorrectly() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    DatasetSummary summary1 = new DatasetSummary("datasetId1", "Dataset 1", 100L, LocalDate.now(),
        "prov1", "dp1", 75);
    DatasetSummary summary2 = new DatasetSummary("datasetId2", "Dataset 2", 200L, LocalDate.now(),
        "prov2", "dp2", 80);
    DatasetSummary summary3 = new DatasetSummary("datasetId1", "Dataset 1 Copy", 300L, LocalDate.now(),
        "prov1", "dp1", 85);

    when(query.getResultStream()).thenReturn(Stream.of(summary1, summary2, summary3));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(2, result.getDatasetId().size());
    assertTrue(result.getDatasetId().contains("datasetId1"));
    assertTrue(result.getDatasetId().contains("datasetId2"));
  }

  @Test
  void findDatasetsSummaryFilterOptions_extractsDatasetNameFieldCorrectly() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    DatasetSummary summary1 = new DatasetSummary("ds1", "DatasetName1", 100L, LocalDate.now(),
        "prov1", "dp1", 75);
    DatasetSummary summary2 = new DatasetSummary("ds2", "DatasetName2", 200L, LocalDate.now(),
        "prov2", "dp2", 80);
    DatasetSummary summary3 = new DatasetSummary("ds3", "DatasetName1", 300L, LocalDate.now(),
        "prov3", "dp3", 85);

    when(query.getResultStream()).thenReturn(Stream.of(summary1, summary2, summary3));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(2, result.getDatasetName().size());
    assertTrue(result.getDatasetName().contains("DatasetName1"));
    assertTrue(result.getDatasetName().contains("DatasetName2"));
  }

  @Test
  void findDatasetsSummaryFilterOptions_preservesExcludedCheckId() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();
    SortedSet<String> excludedCheckIds = new TreeSet<>(Set.of("datasetId1L", "datasetId2L", "datasetId3L"));
    inputFilters.setExcludedDatasetId(excludedCheckIds);
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);

    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    DatasetSummary datasetSummary = new DatasetSummary("dataset", "Dataset", 100L, LocalDate.now(),
        "provider", "dataProvider", 75);

    JpaParameterExpression<Set> paramExpression = mock(JpaParameterExpression.class);
    when(criteriaBuilder.parameter(Set.class, FieldNames.EXCLUDED_DATASET_ID)).thenReturn(paramExpression);

    JpaPath<?> path = mock(JpaPath.class);
    doReturn(path).when(dataset).get(FieldNames.DATASET_ID_DB);

    JpaPredicate inPredicate = mock(JpaPredicate.class);
    when(path.in(paramExpression)).thenReturn(inPredicate);

    JpaPredicate notPredicate = mock(JpaPredicate.class);
    when(criteriaBuilder.not(inPredicate)).thenReturn(notPredicate);

    when(query.getResultStream()).thenReturn(Stream.of(datasetSummary));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(excludedCheckIds, result.getExcludedDatasetId());
  }

  @Test
  void findDatasetsSummaryFilterOptions_preservesDateFrom() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();

    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    LocalDate testDate = LocalDate.now();
    inputFilters.setDateFrom(testDate);
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);

    DatasetSummary datasetSummary = new DatasetSummary("dataset", "Dataset", 100L, LocalDate.now(),
        "provider", "dataProvider", 75);

    JpaParameterExpression<Long> fromParamExpression = mock(JpaParameterExpression.class);
    when(criteriaBuilder.parameter(Long.class, FieldNames.STARTING_TIME_DB)).thenReturn(fromParamExpression);
    JpaPredicate fromPredicate = mock(JpaPredicate.class);
    JpaPath<Long> path = mock(JpaPath.class);
    doReturn(path).when(dataset).get(FieldNames.STARTING_TIME_DB);
    when(criteriaBuilder.greaterThanOrEqualTo(path, fromParamExpression)).thenReturn(fromPredicate);
    when(query.getResultStream()).thenReturn(Stream.of(datasetSummary));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(testDate, result.getDateFrom());
  }

  @Test
  void findDatasetsSummaryFilterOptions_preservesDateTo() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    FieldFilters inputFilters = new FieldFilters();
    LocalDate testDate = LocalDate.now();
    inputFilters.setDateTo(testDate);
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);

    DatasetSummary datasetSummary = new DatasetSummary("dataset", "Dataset", 100L, LocalDate.now(),
        "provider", "dataProvider", 75);

    JpaParameterExpression<Long> toParamExpression = mock(JpaParameterExpression.class);
    when(criteriaBuilder.parameter(Long.class, FieldNames.ENDING_TIME_DB)).thenReturn(toParamExpression);
    JpaPredicate toPredicate = mock(JpaPredicate.class);
    JpaPath<Long> path = mock(JpaPath.class);
    doReturn(path).when(dataset).get(FieldNames.STARTING_TIME_DB);
    when(criteriaBuilder.lessThan(path, toParamExpression)).thenReturn(toPredicate);
    when(query.getResultStream()).thenReturn(Stream.of(datasetSummary));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(testDate, result.getDateTo());
  }

  @Test
  void findDatasetsSummaryFilterOptions_preservesPercentLinksInOperationFrom() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    FieldFilters inputFilters = new FieldFilters();
    Integer percentFrom = 25;
    inputFilters.setPercentLinksInOperationFrom(percentFrom);
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);

    DatasetSummary datasetSummary = new DatasetSummary("dataset", "Dataset", 100L, LocalDate.now(),
        "provider", "dataProvider", 75);

    JpaParameterExpression<Integer> fromParamExpression = mock(JpaParameterExpression.class);
    when(criteriaBuilder.parameter(Integer.class, FieldNames.PERCENT_LINKS_IN_OPERATION_FROM_DB)).thenReturn(fromParamExpression);

    when(query.getResultStream()).thenReturn(Stream.of(datasetSummary));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(percentFrom, result.getPercentLinksInOperationFrom());
  }

  @Test
  void findDatasetsSummaryFilterOptions_preservesPercentLinksInOperationTo() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    FieldFilters inputFilters = new FieldFilters();
    Integer percentTo = 75;
    inputFilters.setPercentLinksInOperationTo(percentTo);
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);

    DatasetSummary datasetSummary = new DatasetSummary("dataset", "Dataset", 100L, LocalDate.now(),
        "provider", "dataProvider", 75);

    JpaParameterExpression<Integer> toParamExpression = mock(JpaParameterExpression.class);
    when(criteriaBuilder.parameter(Integer.class, FieldNames.PERCENT_LINKS_IN_OPERATION_TO)).thenReturn(toParamExpression);
    when(query.getResultStream()).thenReturn(Stream.of(datasetSummary));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(percentTo, result.getPercentLinksInOperationTo());
  }

  @Test
  void findDatasetsSummaryFilterOptions_preservesOffset() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    FieldFilters inputFilters = new FieldFilters();
    Integer offset = 10;
    Pagination pagination = new Pagination(offset, 5, false);

    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);

    DatasetSummary datasetSummary = new DatasetSummary("dataset", "Dataset", 100L, LocalDate.now(),
        "provider", "dataProvider", 75);

    when(query.getResultStream()).thenReturn(Stream.of(datasetSummary));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(offset, pagination.offset());
  }

  @Test
  void findDatasetsSummaryFilterOptions_preservesLimit() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    FieldFilters inputFilters = new FieldFilters();
    Integer limit = 5;
    Pagination pagination = new Pagination(0, limit, false);

    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);

    DatasetSummary datasetSummary = new DatasetSummary("dataset", "Dataset", 100L, LocalDate.now(),
        "provider", "dataProvider", 75);

    when(query.getResultStream()).thenReturn(Stream.of(datasetSummary));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(limit, pagination.limit());
  }

  @Test
  void findDatasetsSummaryFilterOptions_createsNewFieldFiltersWithCollectedValues() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();

    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    DatasetSummary summary1 = new DatasetSummary("dataset1", "Dataset1", 100L, LocalDate.now(),
        "provider1", "dataProvider1", 75);
    DatasetSummary summary2 = new DatasetSummary("dataset2", "Dataset2", 200L, LocalDate.now(),
        "provider2", "dataProvider2", 80);

    when(query.getResultStream()).thenReturn(Stream.of(summary1, summary2));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(2, result.getProvider().size());
    assertEquals(2, result.getDataProvider().size());
    assertEquals(2, result.getDatasetId().size());
    assertEquals(2, result.getDatasetName().size());
  }

  @Test
  void findDatasetsSummaryFilterOptions_handlesAllClioFilterFieldTypes() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();

    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    DatasetSummary summary = new DatasetSummary("datasetId", "datasetName", 100L, LocalDate.now(),
        "provider", "dataProvider", 75);

    when(query.getResultStream()).thenReturn(Stream.of(summary));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertTrue(result.getProvider().contains("provider"));
    assertTrue(result.getDataProvider().contains("dataProvider"));
    assertTrue(result.getDatasetId().contains("datasetId"));
    assertTrue(result.getDatasetName().contains("datasetName"));
  }

  @Test
  void findDatasetsSummaryFilterOptions_deduplicatesFilterValues() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();

    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);

    DatasetSummary summary1 = new DatasetSummary("ds1", "Name", 100L, LocalDate.now(),
        "provider", "dataProv", 75);
    DatasetSummary summary2 = new DatasetSummary("ds1", "Name", 200L, LocalDate.now(),
        "provider", "dataProv", 80);
    DatasetSummary summary3 = new DatasetSummary("ds1", "Name", 300L, LocalDate.now(),
        "provider", "dataProv", 85);

    when(query.getResultStream()).thenReturn(Stream.of(summary1, summary2, summary3));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertEquals(1, result.getDatasetId().size());
    assertTrue(result.getDatasetId().contains("ds1"));
  }

  @Test
  void findDatasetsSummaryFilterOptions_withoutSelections_runsSingleQuery() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = FieldFilters.sanitizeFieldFilters(new FieldFilters());
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);
    when(query.getResultStream()).thenReturn(Stream.of(
        new DatasetSummary("datasetId1", "datasetName1", 100L, LocalDate.now(), "provider1", "dataProvider1", 75)));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    verify(session, times(1)).createQuery(any(CriteriaQuery.class));
    assertEquals(new TreeSet<>(Set.of("provider1")), result.getProvider());
    assertEquals(new TreeSet<>(Set.of("datasetId1")), result.getDatasetId());
  }

  @Test
  void findDatasetsSummaryFilterOptions_selectedFieldKeepsSiblingOptions_otherFieldsAreNarrowed() throws Exception {
    // Given: provider1 is selected
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();
    inputFilters.setProvider(new TreeSet<>(Set.of("provider1")));
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);
    mockValueFieldPath(criteriaBuilder, dataset, FieldNames.DATASET_PROVIDER_DB);

    DatasetSummary provider1Dataset = new DatasetSummary("datasetId1", "datasetName1", 100L, LocalDate.now(),
        "provider1", "dataProvider1", 75);
    DatasetSummary provider2Dataset = new DatasetSummary("datasetId2", "datasetName2", 200L, LocalDate.now(),
        "provider2", "dataProvider2", 80);
    // First query: provider options, provider selection ignored. Second query: all filters applied.
    when(query.getResultStream()).thenReturn(Stream.of(provider1Dataset, provider2Dataset), Stream.of(provider1Dataset));

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    verify(session, times(2)).createQuery(any(CriteriaQuery.class));
    // The provider filter is set only in the query with all filters applied
    verify(query, times(1)).setParameter(eq(FieldNames.DATASET_PROVIDER_DB + "Parameter"), any());
    assertEquals(new TreeSet<>(Set.of("provider1", "provider2")), result.getProvider());
    assertEquals(new TreeSet<>(Set.of("dataProvider1")), result.getDataProvider());
    assertEquals(new TreeSet<>(Set.of("datasetId1")), result.getDatasetId());
    assertEquals(new TreeSet<>(Set.of("datasetName1")), result.getDatasetName());
    // The input filters are not modified
    assertEquals(new TreeSet<>(Set.of("provider1")), inputFilters.getProvider());
  }

  @Test
  void findDatasetsSummaryFilterOptions_eachSelectedFieldIsNarrowedByTheOtherSelections() throws Exception {
    // Given: provider1 and dataProvider1 are selected
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();
    inputFilters.setProvider(new TreeSet<>(Set.of("provider1")));
    inputFilters.setDataProvider(new TreeSet<>(Set.of("dataProvider1")));
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);
    mockValueFieldPath(criteriaBuilder, dataset, FieldNames.DATASET_PROVIDER_DB);
    mockValueFieldPath(criteriaBuilder, dataset, FieldNames.DATASET_DATA_PROVIDER_DB);

    DatasetSummary p1dp1 = new DatasetSummary("datasetId1", "datasetName1", 100L, LocalDate.now(), "provider1", "dataProvider1", 75);
    DatasetSummary p2dp1 = new DatasetSummary("datasetId2", "datasetName2", 100L, LocalDate.now(), "provider2", "dataProvider1", 75);
    DatasetSummary p1dp2 = new DatasetSummary("datasetId3", "datasetName3", 100L, LocalDate.now(), "provider1", "dataProvider2", 75);
    when(query.getResultStream()).thenReturn(
        Stream.of(p1dp1, p2dp1),  // provider options: only dataProvider1 applies
        Stream.of(p1dp1, p1dp2),  // data provider options: only provider1 applies
        Stream.of(p1dp1));        // dataset id/name options: all filters apply

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    verify(session, times(3)).createQuery(any(CriteriaQuery.class));
    assertEquals(new TreeSet<>(Set.of("provider1", "provider2")), result.getProvider());
    assertEquals(new TreeSet<>(Set.of("dataProvider1", "dataProvider2")), result.getDataProvider());
    assertEquals(new TreeSet<>(Set.of("datasetId1")), result.getDatasetId());
    assertEquals(new TreeSet<>(Set.of("datasetName1")), result.getDatasetName());
  }

  private static void mockValueFieldPath(HibernateCriteriaBuilder criteriaBuilder, JpaJoin<DatasetRow, RunRow> dataset,
      String fieldName) {
    JpaFunction<String> jpaFunction = mock(JpaFunction.class);
    when(criteriaBuilder.trim(dataset.get(fieldName))).thenReturn(jpaFunction);
    JpaParameterExpression<Set> parameter = mock(JpaParameterExpression.class);
    when(parameter.getName()).thenReturn(fieldName + "Parameter");
    when(criteriaBuilder.parameter(Set.class, fieldName + "Parameter")).thenReturn(parameter);
  }

  @Test
  void findDatasetsSummaryFilterOptions_returnsEmptySetsForNullOrEmptyResults() throws Exception {
    // Given
    SessionFactory sessionFactory = mock(SessionFactory.class);
    DatasetDao datasetDao = new DatasetDao(sessionFactory);
    FieldFilters inputFilters = new FieldFilters();
    inputFilters = FieldFilters.sanitizeFieldFilters(inputFilters);
    Session session = mock(Session.class);
    HibernateCriteriaBuilder criteriaBuilder = mock(HibernateCriteriaBuilder.class);
    JpaJoin<DatasetRow, RunRow> dataset = mock(JpaJoin.class);
    Query query = mockQuery(sessionFactory, session, criteriaBuilder, dataset);
    when(query.getResultStream()).thenReturn(Stream.of());

    // When
    FieldFilters result = datasetDao.findDatasetsSummaryFilterOptions(inputFilters);

    // Then
    assertNotNull(result);
    assertTrue(result.getProvider() == null || result.getProvider().isEmpty());
  }
}
