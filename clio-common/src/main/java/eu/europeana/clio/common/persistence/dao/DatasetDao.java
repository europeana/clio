package eu.europeana.clio.common.persistence.dao;

import static eu.europeana.clio.common.model.FieldFilters.copyOf;
import static eu.europeana.clio.common.persistence.dao.DatasetDaoSupport.getDatasetCheckSummaryTypedQuery;
import static eu.europeana.clio.common.persistence.dao.DatasetDaoSupport.getDatasetSummaryTypedQuery;

import eu.europeana.clio.common.exception.PersistenceException;
import eu.europeana.clio.common.model.ClioFilterField;
import eu.europeana.clio.common.model.Dataset;
import eu.europeana.clio.common.model.DatasetCheckSummary;
import eu.europeana.clio.common.model.DatasetSummary;
import eu.europeana.clio.common.model.FieldFilters;
import eu.europeana.clio.common.model.PagedDatasetResult;
import eu.europeana.clio.common.model.Pagination;
import eu.europeana.clio.common.persistence.HibernateSessionUtils;
import eu.europeana.clio.common.persistence.model.DatasetRow;
import jakarta.persistence.TypedQuery;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.hibernate.SessionFactory;

/**
 * Data access object for (Clio) datasets.
 */
public class DatasetDao {

  private final HibernateSessionUtils hibernateSessionUtils;

  /**
   * Constructor.
   *
   * @param sessionFactory The connection to the Clio persistence. Should be connected. This object does not close the
   * connection.
   */
  public DatasetDao(SessionFactory sessionFactory) {
    this.hibernateSessionUtils = new HibernateSessionUtils(sessionFactory);
  }

  /**
   * Create (i.e. persist, if a dataset with the given ID does not yet exist) or update (otherwise) a dataset.
   *
   * @param dataset The dataset to persist or update.
   * @throws PersistenceException In case there was a persistence problem.
   */
  public void createOrUpdateDataset(Dataset dataset) throws PersistenceException {
    hibernateSessionUtils.performInTransaction(session -> {
      final DatasetRow existingRow = session.find(DatasetRow.class, dataset.getDatasetId());
      if (existingRow == null) {
        final DatasetRow newRow = new DatasetRow(dataset.getDatasetId());
        setPropertiesToRow(dataset, newRow);
        session.persist(newRow);
      } else {
        setPropertiesToRow(dataset, existingRow);
      }
      return null;
    });
  }

  private void setPropertiesToRow(Dataset dataset, DatasetRow row) {
    row.setName(dataset.getName());
    row.setSize(dataset.getSize());
    row.setLastIndexTime(dataset.getLastIndexTime());
    row.setProvider(dataset.getProvider());
    row.setDataProvider(dataset.getDataProvider());
  }

  /**
   * Convert dataset.
   *
   * @param row the row
   * @return the dataset
   */
  static Dataset convert(DatasetRow row) {
    return new Dataset(row.getDatasetId(), row.getName(), row.getSize(), row.getLastIndexTime(), row.getProvider(),
        row.getDataProvider());
  }

  /**
   * Find the filter options for the dataset summaries, using associative filtering.
   * <p>
   * The options of each value field ({@link ClioFilterField}) are the values still possible given the selections in all
   * <em>other</em> filters. The field's own selection is ignored when computing its options. As a result:
   * <ul>
   *   <li>a field without a selection lists only the values compatible with the other selections;</li>
   *   <li>a field with a selection still lists its sibling values, so the selection can be extended or changed.</li>
   * </ul>
   * The range filters (dates, percentage of links in operation) and the excluded dataset ids always apply, and are
   * returned unchanged.
   *
   * @param filters the filters
   * @return the field filters holding, per value field, the possible values
   * @throws PersistenceException the persistence exception
   */
  public FieldFilters findDatasetsSummaryFilterOptions(FieldFilters filters) throws PersistenceException {
    return hibernateSessionUtils.performInSession(session -> {
      final FieldFilters fieldFiltersOptions = copyOf(filters);
      // Fields without a selection share the result of the query with all filters applied, run at most once.
      List<DatasetSummary> allFiltersApplied = null;
      for (ClioFilterField clioFilterField : ClioFilterField.values()) {
        final List<DatasetSummary> candidates;
        if (hasFilterFieldSelection(filters, clioFilterField)) {
          final FieldFilters filtersWithoutField = copyOf(filters);
          // clear the current field
          clioFilterField.getValueFilterSetter().accept(filtersWithoutField, null);
          // get the candidates without the field
          candidates = getDatasetSummaryTypedQuery(filtersWithoutField, session).getResultStream().toList();
        } else {
          if (allFiltersApplied == null) {
            allFiltersApplied = getDatasetSummaryTypedQuery(filters, session).getResultStream().toList();
          }
          candidates = allFiltersApplied;
        }
        // set the field with the possible options
        clioFilterField.getValueFilterSetter().accept(fieldFiltersOptions, collectCandidateValues(candidates, clioFilterField));
      }
      return fieldFiltersOptions;
    });
  }

  /**
   * Has filter field selection boolean.
   *
   * @param filters the filters
   * @param field the field
   * @return the boolean
   */
  private static boolean hasFilterFieldSelection(FieldFilters filters, ClioFilterField field) {
    final SortedSet<String> selection = field.getValueFilterGetter().apply(filters);
    return selection != null && !selection.isEmpty();
  }

  /**
   * Collect candidate values sorted set.
   *
   * @param datasetSummaries the dataset summaries
   * @param field the field
   * @return the sorted set
   */
  private static SortedSet<String> collectCandidateValues(List<DatasetSummary> datasetSummaries, ClioFilterField field) {
    return datasetSummaries.stream()
                           .map(field.getDatasetSummaryValueGetter())
                           .filter(value -> value != null && !value.isEmpty())
                           .collect(Collectors.toCollection(TreeSet::new));
  }

  /**
   * Finds datasets summary.
   *
   * @param filters the filters
   * @param pagination the pagination
   * @return the check runs
   * @throws PersistenceException the persistence exception
   */
  public PagedDatasetResult findDatasetSummaries(FieldFilters filters, Pagination pagination) throws PersistenceException {
    List<DatasetSummary> datasetSummaries = hibernateSessionUtils.performInSession(session -> {
      TypedQuery<DatasetSummary> query = getDatasetSummaryTypedQuery(filters, session);
      return query.setFirstResult(pagination.offset()).setMaxResults(pagination.limit() + 1).getResultList();
    });
    PagedDatasetResult pagedDatasetResult;
    if ((long) datasetSummaries.size() <= pagination.limit()) {
      pagedDatasetResult = new PagedDatasetResult(datasetSummaries,
          new Pagination(pagination.offset(), pagination.limit(), false));

    } else {
      pagedDatasetResult = new PagedDatasetResult(datasetSummaries.subList(0, pagination.limit()),
          new Pagination(pagination.offset(), pagination.limit(), true));
    }
    return pagedDatasetResult;
  }

  /**
   * Find dataset check summary list.
   *
   * @param filters the filters
   * @return the list
   * @throws PersistenceException the persistence exception
   */
  public List<DatasetCheckSummary> findDatasetCheckSummary(FieldFilters filters) throws PersistenceException {
    return hibernateSessionUtils.performInSession(session -> {
      TypedQuery<DatasetCheckSummary> query = getDatasetCheckSummaryTypedQuery(filters, session);
      return query.getResultList();
    });
  }
}
